package cn.m8.wsscan;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Offline batch adapter. Inputs are base64 TSV so no APK dependencies or scripting engine are needed. */
public final class CompileEffects {
 public static void main(String[] args)throws Exception{
  BufferedReader in=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8));
  String line;
  while((line=in.readLine())!=null){
   String[] a=line.split("\t",-1);
   for(int i=0;i<a.length;i++)a[i]=new String(Base64.getDecoder().decode(a[i]),StandardCharsets.UTF_8);
   EffectAgentRule r=EffectAgentRule.match(a[0],a[1],a[2],a[3],a[4],Integer.valueOf(a[5]),Integer.valueOf(a[6]),Integer.valueOf(a[7]),Integer.valueOf(a[8]),
     EffectAgentRule.featureKey(Arrays.copyOfRange(a,9,a.length)));
   System.out.println(r==null?"-":r.signature+"\t"+r.rule);
  }
 }
}
