package cn.m8.wsscan;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.zip.CRC32;

/** Reproduce the resource exporter's stable STORED ZIP in a digest, never on disk.
 * Only a match against the selected source's ZIP hash proves an offline import.
 * For other ZIP encoders this is also a local fingerprint after a verified download.
 */
final class ImageShard {
 final long bytes;
 final String sha256;
 private ImageShard(long length,byte[] hash){
  bytes=length;
  StringBuilder s=new StringBuilder(64);
  for(byte b:hash)s.append(Integer.toHexString(256+(b&255)).substring(1));
  sha256=s.toString();
 }
 private static ByteBuffer little(int size){
  return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
 }
 // ZIP version 2.0, no flags/compression, DOS midnight 2026-01-01.
 private static void header(ByteBuffer b,int crc,int length,int nameLength){
  b.putShort((short)20).putShort((short)0).putShort((short)0).putInt(0x5c210000)
   .putInt(crc).putInt(length).putInt(length).putShort((short)nameLength).putShort((short)0);
 }
 static ImageShard read(File dir,SortedSet<String> codes)throws IOException{
  if(codes.isEmpty()||codes.size()>12000)throw new IOException("卡图数量异常");
  MessageDigest sha;
  try{sha=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
  ByteBuffer local=little(30),central=little(46),end=little(22);
  ByteArrayOutputStream directory=new ByteArrayOutputStream();
  CRC32 crc=new CRC32();
  long offset=0;
  byte[] data=new byte[0];
  for(String code:codes){
   if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("卡图核验已中断");
   if(!Artwork.valid(code))throw new IOException("卡图编号无效");
   File file=new File(dir,code+".webp");
   long length=file.length();
   if(length<=0||length>Artwork.LIMIT||offset>0xffffffffL)throw new IOException("卡图缺失或过大");
   int n=(int)length;
   if(data.length<n)data=new byte[Math.max(n,65536)];
   try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
    in.readFully(data,0,n);
    if(in.read()!=-1)throw new IOException("卡图已更改");
   }
   byte[] name=("images/"+code+".webp").getBytes(StandardCharsets.US_ASCII);
   crc.reset();crc.update(data,0,n);
   local.clear();local.putInt(0x04034b50);
   header(local,(int)crc.getValue(),n,name.length);
   sha.update(local.array());sha.update(name);sha.update(data,0,n);

   central.clear();central.putInt(0x02014b50).putShort((short)20);
   header(central,(int)crc.getValue(),n,name.length);
   // No comment, disk or internal flags; Python ZipInfo's default 0600 attributes.
   central.putShort((short)0).putInt(0).putInt(0600<<16).putInt((int)offset);
   directory.write(central.array());directory.write(name);
   offset+=30+name.length+n;
  }
  if(offset>0xffffffffL)throw new IOException("卡图分片过大");
  short count=(short)codes.size();
  end.putInt(0x06054b50).putInt(0).putShort(count).putShort(count)
   .putInt(directory.size()).putInt((int)offset).putShort((short)0);
  sha.update(directory.toByteArray());sha.update(end.array());
  return new ImageShard(offset+directory.size()+22,sha.digest());
 }
}
