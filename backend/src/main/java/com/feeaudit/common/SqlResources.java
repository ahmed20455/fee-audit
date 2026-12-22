package com.feeaudit.common;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** Loads SQL from {@code classpath:sql/<name>.sql} and caches it, keeping queries out of Java strings. */
@Component
public class SqlResources {

    private final ConcurrentMap<String, String> cache = new ConcurrentHashMap<>();

    public String load(String name) {
        return cache.computeIfAbsent(name, SqlResources::read);
    }

    private static String read(String name) {
        var resource = new ClassPathResource("sql/" + name + ".sql");
        try (var in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read SQL resource: " + resource.getPath(), e);
        }
    }
}