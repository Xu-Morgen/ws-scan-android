package cn.m8.wsscan;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Offline JDK regression; android.jar is only needed to link Artwork. */
public final class ImageShardCheck {
 // Python zipfile: sorted codes (not paths), ZipInfo("images/"+code+".webp",
 // (2026,1,1,0,0,0)), create_system=0, writestr with ZIP_STORED.
 private static final String HASH="d9f59691af6e5a6fdd2ba558bc2e6c52343be78f874d63940c87bc6ddc166c1b";
 private static void rejected(Path dir,SortedSet<String> codes)throws Exception{
  try{ImageShard.read(dir.toFile(),codes);throw new AssertionError("Expected rejection");}
  catch(IOException expected){}
 }
 public static void main(String[] args)throws Exception{
  Path dir=Files.createTempDirectory("image-shard-");
  SortedSet<String> codes=new TreeSet<>(Arrays.asList("S_2%2B","S_1+","S_1","S_1"));
  Path first=dir.resolve("S_1.webp"),second=dir.resolve("S_1+.webp"),large=dir.resolve("S_2%2B.webp");
  try{
   Files.writeString(first,"first");Files.writeString(second,"second");
   byte[] data=new byte[76800];
   for(int i=0;i<data.length;i++)data[i]=(byte)i;
   Files.write(large,data);
   ImageShard intact=ImageShard.read(dir.toFile(),codes);
   if(intact.bytes!=77159||!HASH.equals(intact.sha256))throw new AssertionError("Stable ZIP mismatch");
   Files.writeString(first,"other");
   if(HASH.equals(ImageShard.read(dir.toFile(),codes).sha256))throw new AssertionError("Same-size replacement");
   Files.write(first,new byte[0]);rejected(dir,codes);
   Files.delete(first);rejected(dir,codes);
   rejected(dir,new TreeSet<>(Collections.singleton("../outside")));
   System.out.println("Image shard digest, replacement, empty, missing and path checks passed");
  }finally{
   Files.deleteIfExists(first);Files.deleteIfExists(second);Files.deleteIfExists(large);Files.delete(dir);
  }
 }
}
