package com.greenviya.photo;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** AES-256-GCM over stored files. Files written before a key was set are still readable. */
public class EncryptedStorage implements FileStorage {
    private static final byte[] MAGIC = {'G', 'V', 'E', '1'};
    private static final SecureRandom RANDOM = new SecureRandom();

    private final FileStorage inner;
    private final SecretKeySpec key;

    public EncryptedStorage(FileStorage inner, byte[] key) {
        if (key.length != 32) throw new IllegalStateException("FILE_ENCRYPTION_KEY must be 32 bytes, base64 encoded");
        this.inner = inner;
        this.key = new SecretKeySpec(key, "AES");
    }

    @Override
    public void put(String name, byte[] content) {
        byte[] iv = new byte[12];
        RANDOM.nextBytes(iv);
        byte[] sealed = run(Cipher.ENCRYPT_MODE, name, iv, content, 0);
        byte[] out = Arrays.copyOf(MAGIC, MAGIC.length + iv.length + sealed.length);
        System.arraycopy(iv, 0, out, MAGIC.length, iv.length);
        System.arraycopy(sealed, 0, out, MAGIC.length + iv.length, sealed.length);
        inner.put(name, out);
    }

    @Override
    public byte[] get(String name) {
        byte[] data = inner.get(name);
        if (data.length < 16 || !Arrays.equals(data, 0, 4, MAGIC, 0, 4)) return data;
        return run(Cipher.DECRYPT_MODE, name, Arrays.copyOfRange(data, 4, 16), data, 16);
    }

    @Override
    public void delete(String name) { inner.delete(name); }

    /** The file name is authenticated too, so one person's file cannot be swapped in under another's name. */
    private byte[] run(int mode, String name, byte[] iv, byte[] in, int offset) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(128, iv));
            cipher.updateAAD(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return cipher.doFinal(in, offset, in.length - offset);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("File could not be decrypted or encrypted", e);
        }
    }
}
