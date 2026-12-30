package com.example.backend.model.enums;

public enum ImageType {

    PROFILE("profiles"),
    POST("posts"),
    VERIFICATION("verifications");

    private final String directory;

    ImageType(String directory) {
        this.directory = directory;
    }

    public String getDirectory() {
        return directory;
    }
}