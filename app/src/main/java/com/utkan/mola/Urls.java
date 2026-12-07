package com.utkan.mola;

import java.net.URLEncoder;

/** Adres çubuğu mantığı: adres gibi görünüyorsa açar, değilse Google'da arar. */
public final class Urls {
    private Urls() {}

    public static String fromInput(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (t.isEmpty()) return null;
        if (t.startsWith("https://")) return t;
        if (t.startsWith("http://")) return "https://" + t.substring(7);
        if (!t.contains(" ") && t.contains(".") && !t.startsWith(".") && !t.endsWith(".")) {
            return "https://" + t;
        }
        try {
            return "https://www.google.com/search?q=" + URLEncoder.encode(t, "UTF-8");
        } catch (Exception e) {
            return null;
        }
    }
}
