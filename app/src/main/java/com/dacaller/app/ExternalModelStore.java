package com.dacaller.app;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Blocking private storage foundation, not an inference engine or a model catalog.
 * The caller supplies its noBackupFilesDir/models directory, reviewed exact specs
 * and a real format validator. Never pass a SAF display name as a filesystem path.
 * Run off the UI thread. File fsync + atomic rename does not establish physical
 * power-loss durability; actual Android filesystem/SAF execution is still needed.
 */
final class ExternalModelStore {
 enum Slot { AI, STT }
 enum Code { LICENSE, SIZE, HASH, FORMAT, DISK, CANCELLED, BUSY, STORAGE, CORRUPT, STALE }
 static final long RESERVE_BYTES=32L*1024*1024,MAX_MODEL_BYTES=2L*1024*1024*1024;
 private static final int META_MAGIC=0xDA015001,MAX_META=16384;
 private static final String GENERATION="g-[a-f0-9]{64}-[a-f0-9]{32}",STAGING="stage-[a-f0-9]{32}";
 static final class Failure extends IOException {
  final Code code;
  Failure(Code code){super("External model storage: "+code.name());this.code=code;}
 }
 interface Source { InputStream open(Artifact artifact)throws IOException; }
 interface FormatValidator { void validate(Artifact artifact,File stagedFile)throws IOException; }
 interface Space { long available(File directory); }
 interface AtomicMove { void replace(Path from,Path to)throws IOException; }
 static final class Artifact {
  final String id,format,sha256;final long bytes;
  Artifact(String id,String format,long bytes,String sha256){
   if(!identifier(id)||!identifier(format)||bytes<1||bytes>MAX_MODEL_BYTES||sha256==null||!sha256.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid reviewed artifact spec");
   this.id=id;this.format=format;this.bytes=bytes;this.sha256=sha256;
  }
 }
 static final class Spec {
  final Slot slot;final String id,license,source,attribution,fingerprint;final List<Artifact> artifacts;final long bytes;
  Spec(Slot slot,String id,String license,String source,String attribution,List<Artifact> artifacts){
   if(slot==null||!identifier(id)||!("MIT".equals(license)||"Apache-2.0".equals(license)||"CC-BY-4.0".equals(license))
     ||source==null||source.length()>1024||attribution==null||attribution.trim().isEmpty()||attribution.length()>1024
     ||artifacts==null||artifacts.isEmpty()||artifacts.size()>8)throw new IllegalArgumentException("Invalid reviewed model spec");
   URI uri;try{uri=URI.create(source);}catch(IllegalArgumentException invalid){throw new IllegalArgumentException("Invalid model source");}
   if(!"https".equals(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||uri.getFragment()!=null)throw new IllegalArgumentException("Invalid model source");
   List<Artifact> copy=new ArrayList<>(artifacts);Set<String> ids=new HashSet<>();long total=0;
   for(Artifact a:copy){if(a==null||!ids.add(a.id))throw new IllegalArgumentException("Duplicate model artifact");total+=a.bytes;}
   if(total>MAX_MODEL_BYTES)throw new IllegalArgumentException("Model exceeds the explicit storage limit");
   copy.sort(Comparator.comparing(a->a.id));this.slot=slot;this.id=id;this.license=license;this.source=source;this.attribution=attribution;
   this.artifacts=Collections.unmodifiableList(copy);bytes=total;fingerprint=hex(sha().digest(encode()));
  }
  private byte[] encode(){
   try{
    ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);
    out.writeInt(META_MAGIC);out.writeUTF(slot.name());out.writeUTF(id);out.writeUTF(license);out.writeUTF(source);out.writeUTF(attribution);out.writeInt(artifacts.size());
    for(Artifact a:artifacts){out.writeUTF(a.id);out.writeUTF(a.format);out.writeLong(a.bytes);out.writeUTF(a.sha256);}
    out.flush();byte[] data=bytes.toByteArray();if(data.length>MAX_META)throw new IllegalArgumentException("Model metadata exceeds its bound");return data;
   }catch(IOException impossible){throw new IllegalStateException(impossible);}
  }
 }
 /** Construct only after the UI has shown the reviewed license/attribution and
  * received explicit consent. The receipt cannot authorize a different spec. */
 static final class LicenseReceipt {
  private final String fingerprint;
  private LicenseReceipt(Spec spec){fingerprint=spec.fingerprint;}
  static LicenseReceipt confirmed(Spec spec){return new LicenseReceipt(spec);}
 }
 /** Cancellation closes an attached stream to unblock reads; the SAF adapter
  * must also cancel an in-progress ContentResolver open with CancellationSignal.
  * Close may block in a provider: call cancel off the UI thread. */
 static final class Transfer {
  private boolean cancelled,committed,started,uncertain;private InputStream input;
  boolean cancel(){
   InputStream close;
   synchronized(this){if(committed||uncertain)return false;cancelled=true;close=input;}
   if(close!=null)try{close.close();}catch(IOException ignored){}
   return true;
  }
  synchronized void check()throws Failure {if(cancelled)throw new Failure(Code.CANCELLED);}
  synchronized void begin()throws Failure {check();if(started)throw new IllegalArgumentException("A transfer is single-use");started=true;}
  synchronized void attach(InputStream stream)throws IOException {check();input=stream;}
  synchronized void detach(){input=null;}
  synchronized boolean selectionMayHaveChanged(){return committed||uncertain;}
  synchronized void publish(IOAction action)throws IOException {
   check();uncertain=true;action.run();committed=true;uncertain=false;
  }
 }
 private interface IOAction { void run()throws IOException; }
 static final class Stored {
  final Spec spec;final String generation;
  final Map<String,File> files;
  // Never READY: loading, engine compatibility and inference are separate work.
  final String state="STORED_HASH_VERIFIED_ENGINE_UNAVAILABLE";
  Stored(Spec spec,String generation,Map<String,File> files){this.spec=spec;this.generation=generation;this.files=Collections.unmodifiableMap(files);}
 }
 static final class Result {
  final Stored stored;final boolean cleanupPending;
  Result(Stored stored,boolean pending){this.stored=stored;cleanupPending=pending;}
 }
 private final Path root;private final FormatValidator validator;private final Space space;private final AtomicMove move;
 ExternalModelStore(File privateDirectory,FormatValidator validator)throws IOException {
  this(privateDirectory,validator,File::getUsableSpace,(from,to)->Files.move(from,to,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING));
 }
 ExternalModelStore(File privateDirectory,FormatValidator validator,Space space,AtomicMove move)throws IOException {
  if(privateDirectory==null||validator==null||space==null||move==null)throw new IllegalArgumentException("Storage dependencies required");
  root=privateDirectory.toPath().toAbsolutePath().normalize();this.validator=validator;this.space=space;this.move=move;directory(root);
 }
 /** Every operation takes the same process/instance-independent file lock. */
 private final class Guard implements AutoCloseable {
  final FileChannel channel;final FileLock lock;
  Guard()throws IOException {
   Path path=root.resolve(".lock");if(Files.isSymbolicLink(path))throw new Failure(Code.STORAGE);
   channel=FileChannel.open(path,StandardOpenOption.CREATE,StandardOpenOption.WRITE);
   FileLock taken;
   try{taken=channel.tryLock();}catch(OverlappingFileLockException busy){channel.close();throw new Failure(Code.BUSY);}
   catch(IOException failed){channel.close();throw failed;}
   if(taken==null){channel.close();throw new Failure(Code.BUSY);}lock=taken;
  }
  public void close()throws IOException {try{lock.release();}finally{channel.close();}}
 }
 Stored selected(Slot slot)throws IOException {
  try(Guard ignored=new Guard()){return read(slot);}
 }
 /** Identity only, not an integrity/inference claim. Allows the user to confirm
  * scoped deletion/replacement of a corrupt or missing payload. */
 String selectedGeneration(Slot slot)throws IOException {
  try(Guard ignored=new Guard()){return pointerGeneration(slot);}
 }
 /** Bind confirmation to the exact displayed selection. Null explicitly means
  * the slot was empty; it must never authorize replacing a newly stored model.
  * Check under the transaction lock before opening any external source. */
 Result importModel(Spec spec,String expectedGeneration,LicenseReceipt receipt,Source source,Transfer transfer)throws IOException {
  if(spec==null||source==null||transfer==null)throw new IllegalArgumentException("Import dependencies required");
  if(expectedGeneration!=null&&!expectedGeneration.matches(GENERATION))throw new IllegalArgumentException("Invalid expected selection");
  if(receipt==null||!spec.fingerprint.equals(receipt.fingerprint))throw new Failure(Code.LICENSE);
  try(Guard ignored=new Guard()){
   transfer.begin();
   String prior=pointerGeneration(spec.slot);
   if(!java.util.Objects.equals(prior,expectedGeneration))throw new Failure(Code.STALE);
   Path slot=slot(spec.slot);String nonce=nonce();Path stage=slot.resolve("stage-"+nonce);
   String generation="g-"+spec.fingerprint+"-"+nonce;Path published=slot.resolve(generation);
   Path pointer=slot.resolve("pointer-"+nonce);boolean promoted=false,committed=false;Throwable pending=null;
   try{
    transfer.check();budget(slot,spec.bytes);Files.createDirectory(stage);long remaining=spec.bytes;
    for(int index=0;index<spec.artifacts.size();index++){
     Artifact artifact=spec.artifacts.get(index);Path file=stage.resolve("p-"+index);
     copy(source,artifact,file,transfer,slot,remaining);remaining-=artifact.bytes;
     transfer.check();try{validator.validate(artifact,file.toFile());}catch(IOException|RuntimeException invalid){throw new Failure(Code.FORMAT);}
     if(!regular(file)||Files.size(file)!=artifact.bytes||!hashFile(file).equals(artifact.sha256))throw new Failure(Code.HASH);
     transfer.check();
    }
    synced(stage.resolve("model.meta"),spec.encode());audit(spec,stage);transfer.check();move.replace(stage,published);promoted=true;
    audit(spec,published);
    synced(pointer,(generation+"\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    transfer.publish(()->{move.replace(pointer,slot.resolve("current"));expectPointer(slot.resolve("current"),generation+"\n");});committed=true;
    Stored stored=stored(spec,generation,published);boolean cleanupPending=false;
    if(prior!=null)try{if(Files.exists(slot.resolve(prior),LinkOption.NOFOLLOW_LINKS))removeGeneration(slot.resolve(prior));}catch(IOException cleanup){cleanupPending=true;}
    return new Result(stored,cleanupPending);
   }catch(IOException failure){
    try{transfer.check();}catch(Failure cancelled){pending=cancelled;throw cancelled;}
    pending=failure;throw failure;
   }catch(RuntimeException|Error failure){pending=failure;throw failure;}
   finally{
    try{
     Files.deleteIfExists(pointer);
     // Keep a possibly selected complete generation on any publication error,
     // including unchecked failures. Never mistake that outcome for cancellation.
     if(!committed){
      if(promoted&&!transfer.selectionMayHaveChanged()&&Files.exists(published,LinkOption.NOFOLLOW_LINKS))removeGeneration(published);
      if(Files.exists(stage,LinkOption.NOFOLLOW_LINKS))removeGeneration(stage);
     }
    }catch(IOException cleanup){if(pending!=null)pending.addSuppressed(cleanup);else throw cleanup;}
   }
  }
 }
 /** An explicit confirmation must bind the exact displayed generation, even
  * when a replacement contains the same model bytes. Null is never "delete all". */
 Result delete(Slot slot,String expectedGeneration)throws IOException {
  try(Guard ignored=new Guard()){
   String current=pointerGeneration(slot);
   if(current==null||expectedGeneration==null||!current.equals(expectedGeneration))throw new Failure(Code.STALE);
   Path base=slot(slot),temporary=base.resolve("pointer-"+nonce());
   try{synced(temporary,"EMPTY\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));move.replace(temporary,base.resolve("current"));expectPointer(base.resolve("current"),"EMPTY\n");}
   finally{Files.deleteIfExists(temporary);}
   boolean pending=false;try{if(Files.exists(base.resolve(current),LinkOption.NOFOLLOW_LINKS))removeGeneration(base.resolve(current));}catch(IOException failed){pending=true;}
   return new Result(null,pending);
  }
 }
 /** Only abandoned staging directories; committed generations are never guessed
  * to be disposable when their selection metadata is missing or corrupt. */
 int recoverStaging()throws IOException {
  try(Guard ignored=new Guard()){
   int count=0;
   for(Slot value:Slot.values()){
    Path directory=slot(value);
    try(DirectoryStream<Path> children=Files.newDirectoryStream(directory)){
     for(Path child:children)if(child.getFileName().toString().matches(STAGING)){removeGeneration(child);count++;}
    }
   }
   return count;
  }
 }
 private void copy(Source source,Artifact artifact,Path target,Transfer transfer,Path slot,long remaining)throws IOException {
  MessageDigest digest=sha();long written=0;int empty=0;byte[] buffer=new byte[65536];
  transfer.check();
  try(InputStream input=source.open(artifact)){
   if(input==null)throw new Failure(Code.STORAGE);
   transfer.attach(input);
   try(FileChannel output=FileChannel.open(target,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE)){
    while(true){
     transfer.check();int got=input.read(buffer,0,(int)Math.min(buffer.length,artifact.bytes-written+1));
     if(got<0)break;if(got==0){if(++empty>8)throw new Failure(Code.STORAGE);continue;}empty=0;
     if(got>artifact.bytes-written)throw new Failure(Code.SIZE);
     budget(slot,remaining-written);writeFully(output,ByteBuffer.wrap(buffer,0,got));digest.update(buffer,0,got);written+=got;
    }
    transfer.check();if(written!=artifact.bytes)throw new Failure(Code.SIZE);
    if(!hex(digest.digest()).equals(artifact.sha256))throw new Failure(Code.HASH);output.force(true);
   }finally{transfer.detach();}
  }
 }
 private String pointerGeneration(Slot value)throws IOException {
  Path base=slot(value),pointer=base.resolve("current");
  if(!Files.exists(pointer,LinkOption.NOFOLLOW_LINKS))return null;
  if(!regular(pointer)||Files.size(pointer)>128)throw new Failure(Code.CORRUPT);
  String text=new String(Files.readAllBytes(pointer),java.nio.charset.StandardCharsets.US_ASCII);
  if("EMPTY\n".equals(text))return null;
  if(!text.matches(GENERATION+"\n"))throw new Failure(Code.CORRUPT);
  return text.substring(0,text.length()-1);
 }
 private Stored read(Slot value)throws IOException {
  String generation=pointerGeneration(value);if(generation==null)return null;
  Path directory=slot(value).resolve(generation);
  if(!Files.isDirectory(directory,LinkOption.NOFOLLOW_LINKS))throw new Failure(Code.CORRUPT);
  Path meta=directory.resolve("model.meta");if(!regular(meta)||Files.size(meta)>MAX_META)throw new Failure(Code.CORRUPT);
  Spec spec=decode(Files.readAllBytes(meta));
  if(spec.slot!=value||!generation.startsWith("g-"+spec.fingerprint+"-"))throw new Failure(Code.CORRUPT);
  audit(spec,directory);return stored(spec,generation,directory);
 }
 private static void audit(Spec spec,Path directory)throws IOException {
  if(!Files.isDirectory(directory,LinkOption.NOFOLLOW_LINKS))throw new Failure(Code.CORRUPT);
  Path meta=directory.resolve("model.meta");
  if(!regular(meta)||Files.size(meta)>MAX_META||!java.util.Arrays.equals(Files.readAllBytes(meta),spec.encode()))throw new Failure(Code.CORRUPT);
  Set<String> expected=new HashSet<>();expected.add("model.meta");
  for(int index=0;index<spec.artifacts.size();index++){
   expected.add("p-"+index);Path file=directory.resolve("p-"+index);Artifact artifact=spec.artifacts.get(index);
   if(!regular(file)||Files.size(file)!=artifact.bytes||!hashFile(file).equals(artifact.sha256))throw new Failure(Code.CORRUPT);
  }
  try(DirectoryStream<Path> files=Files.newDirectoryStream(directory)){
   for(Path child:files)if(!expected.remove(child.getFileName().toString()))throw new Failure(Code.CORRUPT);
  }
  if(!expected.isEmpty())throw new Failure(Code.CORRUPT);
 }
 private static Stored stored(Spec spec,String generation,Path directory){
  Map<String,File> files=new LinkedHashMap<>();for(int i=0;i<spec.artifacts.size();i++)files.put(spec.artifacts.get(i).id,directory.resolve("p-"+i).toFile());
  return new Stored(spec,generation,files);
 }
 private static Spec decode(byte[] data)throws IOException {
  try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(data))){
   if(in.readInt()!=META_MAGIC)throw new Failure(Code.CORRUPT);
   Slot slot=Slot.valueOf(in.readUTF());String id=in.readUTF(),license=in.readUTF(),source=in.readUTF(),attribution=in.readUTF();int count=in.readInt();
   if(count<1||count>8)throw new Failure(Code.CORRUPT);List<Artifact> artifacts=new ArrayList<>();
   for(int i=0;i<count;i++)artifacts.add(new Artifact(in.readUTF(),in.readUTF(),in.readLong(),in.readUTF()));
   if(in.read()!=-1)throw new Failure(Code.CORRUPT);Spec spec=new Spec(slot,id,license,source,attribution,artifacts);
   if(!java.util.Arrays.equals(data,spec.encode()))throw new Failure(Code.CORRUPT);return spec;
  }catch(Failure known){throw known;}catch(IOException|IllegalArgumentException invalid){throw new Failure(Code.CORRUPT);}
 }
 private Path slot(Slot slot)throws IOException {if(slot==null)throw new IllegalArgumentException("Slot required");Path path=root.resolve(slot.name().toLowerCase(java.util.Locale.ROOT));directory(path);return path;}
 private void budget(Path path,long pending)throws Failure {long available=space.available(path.toFile());if(available<RESERVE_BYTES||pending>available-RESERVE_BYTES)throw new Failure(Code.DISK);}
 private static void directory(Path path)throws IOException {if(Files.exists(path,LinkOption.NOFOLLOW_LINKS)){if(!Files.isDirectory(path,LinkOption.NOFOLLOW_LINKS))throw new Failure(Code.STORAGE);}else Files.createDirectories(path);}
 private static boolean regular(Path path){return Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS);}
 private static boolean identifier(String value){return value!=null&&value.matches("[a-z0-9][a-z0-9._-]{0,63}")&&!value.contains("..");}
 private static String nonce(){return UUID.randomUUID().toString().replace("-","");}
 private static void synced(Path path,byte[] data)throws IOException {try(FileChannel out=FileChannel.open(path,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE)){writeFully(out,ByteBuffer.wrap(data));out.force(true);}}
 private static void writeFully(FileChannel output,ByteBuffer bytes)throws IOException {
  int empty=0;while(bytes.hasRemaining()){if(output.write(bytes)==0){if(++empty>8)throw new Failure(Code.STORAGE);}else empty=0;}
 }
 private static void expectPointer(Path path,String expected)throws IOException {
  byte[] bytes=expected.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
  if(!regular(path)||Files.size(path)!=bytes.length||!java.util.Arrays.equals(Files.readAllBytes(path),bytes))throw new Failure(Code.STORAGE);
 }
 private static MessageDigest sha(){try{return MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}}
 private static String hex(byte[] data){StringBuilder value=new StringBuilder(data.length*2);for(byte b:data)value.append(Character.forDigit((b>>>4)&15,16)).append(Character.forDigit(b&15,16));return value.toString();}
 private static String hashFile(Path path)throws IOException {MessageDigest digest=sha();try(InputStream in=new FileInputStream(path.toFile())){byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1)digest.update(buffer,0,n);}return hex(digest.digest());}
 private static void removeGeneration(Path directory)throws IOException {
  String name=directory.getFileName().toString();
  if(!(name.matches(GENERATION)||name.matches(STAGING))||!Files.isDirectory(directory,LinkOption.NOFOLLOW_LINKS))throw new Failure(Code.STORAGE);
  List<Path> owned=new ArrayList<>();
  try(DirectoryStream<Path> children=Files.newDirectoryStream(directory)){
   for(Path child:children){String file=child.getFileName().toString();if(!(file.equals("model.meta")||file.matches("p-[0-7]"))||!regular(child))throw new Failure(Code.STORAGE);owned.add(child);}
  }
  for(Path child:owned)Files.delete(child);Files.delete(directory);
 }
}
