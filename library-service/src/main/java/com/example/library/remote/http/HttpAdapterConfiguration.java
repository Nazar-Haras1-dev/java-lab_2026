package com.example.library.remote.http;

import com.example.library.remote.BookActivityLookup;
import com.example.library.remote.CatalogSnapshotLookup;
import com.example.library.remote.RemoteCatalogProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

@Configuration
@ConditionalOnProperty(prefix = "catalog.remote", name = "adapter", havingValue = "http", matchIfMissing = true)
public class HttpAdapterConfiguration {

    @Bean
    public CatalogHttpApi catalogHttpApi(RemoteCatalogProperties properties) {
        RemoteCatalogProperties.Http http = properties.http();
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout((int) http.connectTimeout().toMillis());
        requestFactory.setReadTimeout((int) http.readTimeout().toMillis());
        RestClient restClient = RestClient.builder()
                .baseUrl(http.baseUrl())
                .requestFactory(requestFactory)
                .build();
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient))
                .build()
                .createClient(CatalogHttpApi.class);
    }

    @Bean
    public CatalogSnapshotLookup catalogSnapshotLookup(CatalogHttpApi api) {
        return new HttpCatalogSnapshotLookup(api);
    }

    @Bean
    public BookActivityLookup bookActivityLookup(CatalogHttpApi api) {
        return new HttpBookActivityLookup(api);
    }
}
