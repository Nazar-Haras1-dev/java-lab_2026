package com.example.library.remote;

public enum ClientAdapter {
    HTTP,
    GRPC;

    public static ClientAdapter from(String value) {
        for (ClientAdapter adapter : values()) {
            if (adapter.name().equalsIgnoreCase(value)) {
                return adapter;
            }
        }
        throw new IllegalStateException("Unknown value '" + value + "' of catalog.remote.adapter, allowed: http, grpc");
    }
}
