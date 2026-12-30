package com.example.backend.util;

public final class PhoneNumbers {

    private PhoneNumbers() {
    }

    public static String normalize(String phone) {
        return phone == null ? "" : phone.replaceAll("\\D", "").replaceFirst("^820?", "0");
    }

    public static boolean isValid(String normalizedPhone) {
        return normalizedPhone.matches("0\\d{9,10}");
    }
}
