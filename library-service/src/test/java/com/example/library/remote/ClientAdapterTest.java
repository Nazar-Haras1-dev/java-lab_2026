package com.example.library.remote;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClientAdapterTest {

    @Test
    void from_lowerCaseHttp_returnsHttp() {
        assertThat(ClientAdapter.from("http")).isEqualTo(ClientAdapter.HTTP);
    }

    @Test
    void from_upperCaseGrpc_returnsGrpc() {
        assertThat(ClientAdapter.from("GRPC")).isEqualTo(ClientAdapter.GRPC);
    }

    @Test
    void from_unknownValue_throwsWithValueInMessage() {
        assertThatThrownBy(() -> ClientAdapter.from("soap"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("soap");
    }

    @Test
    void from_nullValue_throws() {
        assertThatThrownBy(() -> ClientAdapter.from(null)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void properties_adapterMissing_defaultsToHttp() {
        RemoteCatalogProperties properties = new RemoteCatalogProperties(null, null, null);

        assertThat(properties.adapter()).isEqualTo("http");
    }
}
