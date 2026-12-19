package mx.local.lupa;
import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.security.*;
import java.util.Locale;

final class Weights {
 // Potente (12+ GB RAM): MAI-UI-8B (imatrix Q4_0 + mmproj Q8_0).
 static final long[] mai8Sizes={4787333888L,752289760L};
 static final String[] mai8Hashes={"1b614fd3b4e297a06d52431385997319a3e9b8eb3d64fab02e066514aebca6df","2018d80ffc7b6bc5502766e95e373205ac731254ca9f320162645c2537be3f4b"};
 // Ligero / Equilibrado (6–8 GB RAM): MAI-UI-2B (imatrix Q4_0 + mmproj Q8_0).
 static final long[] mai2Sizes={1056784064L,445053216L};
 static final String[] mai2Hashes={"91f2225f103f65bebcc379ce356c7538debff0f10bddfb9be91edc384fa42715","abeaacca571eeaf59ff193d3485025d0e532cd9c04501ef6779a685182fe561e"};
 // Respaldo compatible: Sico-GUI-4B (Q4_0 + mmproj F16).
 static final long[] sizes={2634336864L,672423552L};
 static final String[] hashes={"5038943f1ac81f928b3a99428bff791c9549200ff920a20d4bd98b93cb67cdc4","94a13556cfb9079d96a6e04787e587a18829cbb6b04f42e4831999e72b9777e3"};

 static File mai8File(Context c,int i){return new File(c.getNoBackupFilesDir(),i==0?"mai8b.gguf":"mai8b-mmproj.gguf");}
 static File mai2File(Context c,int i){return new File(c.getNoBackupFilesDir(),i==0?"mai2b.gguf":"mai2b-mmproj.gguf");}
 static File sicoFile(Context c,int i){return new File(c.getNoBackupFilesDir(),i==0?"sico.gguf":"vision.gguf");}
 static boolean isMai8(Context c){return mai8File(c,0).length()==mai8Sizes[0]&&mai8File(c,1).length()==mai8Sizes[1];}
 static boolean isMai2(Context c){return mai2File(c,0).length()==mai2Sizes[0]&&mai2File(c,1).length()==mai2Sizes[1];}
 static boolean isMai(Context c){return isMai8(c)||isMai2(c);}
 static boolean isSico(Context c){return sicoFile(c,0).length()==sizes[0]&&sicoFile(c,1).length()==sizes[1];}
 static File file(Context c,int i){
  if(isMai8(c))return mai8File(c,i);
  if(isMai2(c))return mai2File(c,i);
  if(isSico(c))return sicoFile(c,i);
  return mai8File(c,i).isFile()?mai8File(c,i):(mai2File(c,i).isFile()?mai2File(c,i):sicoFile(c,i));
 }
 static boolean ready(Context c){return isMai8(c)||isMai2(c)||isSico(c);}
 static String modelName(Context c){return isMai8(c)?"MAI-UI-8B":(isMai2(c)?"MAI-UI-2B":(isSico(c)?"Sico-GUI-4B":"Sin modelo IA"));}
 static String modelTag(Context c){return isMai8(c)?"8B":(isMai2(c)?"2B":"4B");}
 static void cleanUnusedAi(Context c,String keepId){
  if(!"mai8b".equals(keepId))for(int i=0;i<2;i++)mai8File(c,i).delete();
  if(!"mai2b".equals(keepId))for(int i=0;i<2;i++)mai2File(c,i).delete();
  for(int i=0;i<2;i++)sicoFile(c,i).delete();
 }
 static volatile boolean copying;
 static void install(Context c,Uri uri,int i)throws Exception{
  File tmp=new File(c.getNoBackupFilesDir(),"import_"+i+".part");
  long maxSz=Math.max(mai8Sizes[i],Math.max(mai2Sizes[i],sizes[i]));
  try{
   MessageDigest md=MessageDigest.getInstance("SHA-256");
   long total=0;
   try(InputStream in=c.getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(tmp)){
    byte[] buf=new byte[1024*1024];
    for(int n;(n=in.read(buf))!=-1;){
     total+=n;if(total>maxSz)throw new IOException();
     md.update(buf,0,n);out.write(buf,0,n);
    }
   }
   StringBuilder hash=new StringBuilder();
   for(byte b:md.digest())hash.append(String.format(Locale.ROOT,"%02x",b&255));
   File target=null;
   if(total==mai8Sizes[i]&&mai8Hashes[i].contentEquals(hash))target=mai8File(c,i);
   else if(total==mai2Sizes[i]&&mai2Hashes[i].contentEquals(hash))target=mai2File(c,i);
   else if(total==sizes[i]&&hashes[i].contentEquals(hash))target=sicoFile(c,i);
   if(target==null||!tmp.renameTo(target))throw new IOException();
  }finally{tmp.delete();}
 }
}
