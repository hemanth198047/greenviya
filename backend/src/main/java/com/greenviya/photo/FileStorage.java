package com.greenviya.photo;

/** Replaceable storage. The local implementation is for development and single-server use. */
public interface FileStorage {
    void put(String key, byte[] content);
    byte[] get(String key);
    void delete(String key);
}
