package com.myf.inventory.service;

import com.myf.inventory.dto.ProductoCompraInfo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class ProductoCostoClient {
    private final RestClient client;

    public ProductoCostoClient(@Value("${services.product-url:http://localhost:8082}") String productUrl) {
        this.client = RestClient.create(productUrl);
    }

    public ProductoCompraInfo obtener(Long productoId) {
        try {
            ProductoCompraInfo product = client.get()
                    .uri("/api/admin/productos/{id}", productoId)
                    .retrieve()
                    .body(ProductoCompraInfo.class);
            if (product == null) {
                throw new IllegalArgumentException("No se recibió la información del producto");
            }
            return product;
        } catch (RestClientResponseException error) {
            throw new IllegalArgumentException("No se pudo consultar el producto para registrar el pedido", error);
        }
    }
}
