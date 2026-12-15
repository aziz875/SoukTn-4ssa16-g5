package org.example.productservice.controller;

import org.example.productservice.client.DeliveryClient;
import org.example.productservice.entity.Product;
import org.example.productservice.producer.ProductProducer;
import org.example.productservice.repository.ProductRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
@Tag(name = "Product")
public class ProductController {

    private final ProductRepository repository;
    private final DeliveryClient deliveryClient;
    private final ProductProducer productProducer;

    @GetMapping("/test-deliveries")
    @Operation(summary = "Test Feign call to delivery-service")
    public ResponseEntity<List<Object>> testDeliveries() {
        return ResponseEntity.ok(deliveryClient.getAllDeliveries());
    }

    @PostMapping
    @Operation(summary = "Create product")
    public ResponseEntity<Product> create(@RequestBody Product product) {
        Product savedProduct = repository.save(product);
        productProducer.publish("New product: " + savedProduct.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(savedProduct);
    }

    @GetMapping
    @Operation(summary = "Get all products")
    public ResponseEntity<List<Product>> getAll() {
        return ResponseEntity.ok(repository.findAll());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get product by ID")
    public ResponseEntity<Product> getById(@PathVariable Long id) {
        return repository.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update product")
    public ResponseEntity<Product> update(@PathVariable Long id, @RequestBody Product product) {
        return repository.findById(id)
                .map(existing -> {
                    existing.setShopId(product.getShopId());
                    existing.setName(product.getName());
                    existing.setDescription(product.getDescription());
                    existing.setPrice(product.getPrice());
                    existing.setStockQuantity(product.getStockQuantity());
                    existing.setActive(product.isActive());
                    return ResponseEntity.ok(repository.save(existing));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete product")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        if (repository.existsById(id)) {
            repository.deleteById(id);
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.notFound().build();
    }
}
