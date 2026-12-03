package com.example.library.remote.grpc;

import com.example.library.exception.RemoteDataNotFoundException;
import com.example.library.exception.RemoteServiceUnavailableException;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;

final class GrpcErrorTranslator {

    private GrpcErrorTranslator() {
    }

    static RuntimeException translate(StatusRuntimeException ex, String what) {
        if (ex.getStatus().getCode() == Status.Code.NOT_FOUND) {
            return new RemoteDataNotFoundException("Not found: " + what);
        }
        return new RemoteServiceUnavailableException(
                "Catalog service unavailable while requesting " + what + " (" + ex.getStatus().getCode() + ")", ex);
    }
}
