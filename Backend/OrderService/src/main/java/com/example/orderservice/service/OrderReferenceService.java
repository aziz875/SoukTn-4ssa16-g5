package com.example.orderservice.service;

import com.example.orderservice.client.CatalogClient;
import com.example.orderservice.client.CatalogProductResponse;
import com.example.orderservice.client.UserClient;
import feign.FeignException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrderReferenceService {
    private final UserClient users;
    private final CatalogClient catalog;

    public OrderReferenceService(UserClient users, CatalogClient catalog) {
        this.users = users;
        this.catalog = catalog;
    }

    public void verifyUser(String userId) {
        try {
            users.findById(userId);
        } catch (FeignException exception) {
            throw remoteFailure(exception, "Utilisateur", "User");
        }
    }

    public CatalogProductResponse getProduct(Long productId) {
        CatalogProductResponse product;
        try {
            product = catalog.getById(productId);
        } catch (FeignException exception) {
            throw remoteFailure(exception, "Produit", "ProductService");
        }
        if (product == null
                || !productId.equals(product.id())
                || product.shopId() == null
                || product.shopId() <= 0
                || product.name() == null
                || product.name().isBlank()
                || product.price() == null
                || product.price().signum() < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY, "Réponse invalide du service ProductService");
        }
        return product;
    }

    private ResponseStatusException remoteFailure(FeignException exception, String resource, String service) {
        int remoteStatus = exception.status();
        HttpStatusCode responseStatus = switch (remoteStatus) {
            case 404 -> HttpStatus.NOT_FOUND;
            case 401 -> HttpStatus.UNAUTHORIZED;
            case 403 -> HttpStatus.FORBIDDEN;
            default -> remoteStatus >= 400 && remoteStatus < 500
                    ? HttpStatus.BAD_GATEWAY
                    : HttpStatus.SERVICE_UNAVAILABLE;
        };
        String message = switch (responseStatus.value()) {
            case 404 -> resource + " introuvable";
            case 401, 403 -> "Le service " + service + " a refusé l'accès";
            default -> "Le service " + service + " est indisponible";
        };
        return new ResponseStatusException(responseStatus, message, exception);
    }
}
