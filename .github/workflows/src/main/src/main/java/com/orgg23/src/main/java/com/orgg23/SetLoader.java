package com.orgg23;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

public class SetLoader {
    public static boolean isAudio(String n) {
        return n.toLowerCase(Locale.ROOT).matches(".*\\.(wav|ogg|mp3|m4a|flac|aac)");
    }

    // Set dosyasını açar, sesleri dir içine koyar, ses sayısını döndürür.
    public static int load(InputStream raw, String name, File dir) throws IOException {
        BufferedInputStream in = new BufferedInputStream(raw);
        in.mark(32);
        byte[] h = new byte[16];
        int got = 0, r;
        while (got < 16 && (r = in.read(h, got, 16 - got)) > 0) got += r;
        in.reset();
        String head = new String(h, 0, got, StandardCharsets.ISO_8859_1);
        if (head.startsWith("Rar!")) throw new IOException("Bu bir RAR arşivi. Telefonda açıp ZIP yap, sonra yükle.");
        if (head.startsWith("7z")) throw new IOException("Bu bir 7z arşivi. Telefonda açıp ZIP yap, sonra yükle.");
        File tmp = new File(dir.getPath() + "_tmp");
        clear(tmp);
        tmp.mkdirs();
        int count = 0;
        StringBuilder others = new StringBuilder();
        if (head.startsWith("PK")) {
            try (ZipInputStream zip = new ZipInputStream(in, StandardCharsets.ISO_8859_1)) {
                ZipEntry e;
                while ((e = zip.getNextEntry()) != null) {
                    if (e.isDirectory()) continue;
                    String n = fix(e.getName());
                    n = n.substring(Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\')) + 1);
                    if (isAudio(n)) copy(zip, new File(tmp, String.format(Locale.ROOT, "%04d_%s", count++, n)));
                    else if (others.length() < 200) others.append('\n').append(n);
                }
            } catch (ZipException e) {
                clear(tmp);
                throw new IOException("Arşiv açılamadı (şifreli veya bozuk): " + e.getMessage());
            }
        } else if (isAudio(name)) {
            copy(in, new File(tmp, "0000_" + name.replace('/', '_')));
            count = 1;
        } else {
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < got; i++) hex.append(String.format("%02X ", h[i] & 255));
            clear(tmp);
            throw new IOException("Tanınmayan set biçimi.\nDosya: " + name + "\nİlk baytlar: " + hex + "\n" + head.replaceAll("[^ -~]", "."));
        }
        if (count == 0) {
            clear(tmp);
            throw new IOException("Arşivde ses dosyası yok. İçindekiler:" + others);
        }
        clear(dir);
        if (!tmp.renameTo(dir)) throw new IOException("Set kaydedilemedi");
        return count;
    }

    static String fix(String n) {   // Türkçe dosya adları
        for (char c : n.toCharArray()) if (c > 255) return n;
        String u = new String(n.getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8);
        return u.indexOf('\uFFFD') < 0 ? u : n;
    }

    static void copy(InputStream in, File f) throws IOException {
        try (OutputStream o = new FileOutputStream(f)) {
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
        }
    }

    static void clear(File d) {
        File[] l = d.listFiles();
        if (l != null) for (File f : l) f.delete();
        d.delete();
    }
}
