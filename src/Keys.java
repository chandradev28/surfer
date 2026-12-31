package org.surfer.island;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

class Keys {
  static SecretKey key() throws Exception {
    KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
    ks.load(null);
    if (ks.containsAlias("surfer")) return (SecretKey) ks.getKey("surfer", null);
    KeyGenerator g = KeyGenerator.getInstance("AES", "AndroidKeyStore");
    g.init(
        new KeyGenParameterSpec.Builder("surfer", 3)
            .setBlockModes("GCM")
            .setEncryptionPaddings("NoPadding")
            .build());
    return g.generateKey();
  }

  static void save(Context c, String s) throws Exception {
    Cipher x = Cipher.getInstance("AES/GCM/NoPadding");
    x.init(Cipher.ENCRYPT_MODE, key());
    c.getSharedPreferences("s", 0)
        .edit()
        .putString(
            "token",
            Base64.encodeToString(x.getIV(), 2)
                + "."
                + Base64.encodeToString(x.doFinal(s.getBytes("UTF-8")), 2))
        .apply();
  }

  static String read(Context c) {
    try {
      String[] a = c.getSharedPreferences("s", 0).getString("token", "").split("[.]");
      if (a.length != 2) return "";
      Cipher x = Cipher.getInstance("AES/GCM/NoPadding");
      x.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(a[0], 2)));
      return new String(x.doFinal(Base64.decode(a[1], 2)), "UTF-8");
    } catch (Exception e) {
      return "";
    }
  }
}
