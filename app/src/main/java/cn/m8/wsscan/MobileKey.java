package cn.m8.wsscan;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** A saved NAS app token belongs to one exact endpoint. Never send it to the art CDN. */
final class MobileKey {
 private static final String ALIAS="ws-mobile-key-v1";
 private static SecretKey key()throws Exception{
  KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
  if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
  KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
  g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
     .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
  return g.generateKey();
 }
 static void save(SharedPreferences.Editor p,Endpoint e)throws Exception{
  p.remove("mobileIv").remove("mobileKey");if(e.bearer.isEmpty())return;
  Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());
  c.updateAAD(e.base.getBytes(StandardCharsets.UTF_8));
  p.putString("mobileIv",Base64.encodeToString(c.getIV(),Base64.NO_WRAP));
  p.putString("mobileKey",Base64.encodeToString(c.doFinal(e.bearer.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP));
 }
 static String read(SharedPreferences p)throws Exception{
  String raw=p.getString("mobileKey","");if(raw.isEmpty())return "";
  Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
  c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(p.getString("mobileIv",""),Base64.NO_WRAP)));
  c.updateAAD(p.getString("base","").getBytes(StandardCharsets.UTF_8));
  return new String(c.doFinal(Base64.decode(raw,Base64.NO_WRAP)),StandardCharsets.UTF_8);
 }
}
