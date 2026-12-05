package tn.souktn.dispute.service;

import feign.FeignException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.souktn.dispute.client.OrderClient;
import tn.souktn.dispute.entity.Dispute;
import tn.souktn.dispute.exception.DisputeNotFoundException;
import tn.souktn.dispute.exception.OrderNotFoundException;
import tn.souktn.dispute.exception.OrderServiceUnavailableException;
import tn.souktn.dispute.repository.DisputeRepository;

import java.util.List;

@Service
@Transactional
public class DisputeService {

    private final DisputeRepository repository;
    private final OrderClient orderClient;

    public DisputeService(DisputeRepository repository, OrderClient orderClient) {
        this.repository = repository;
        this.orderClient = orderClient;
    }

    public Dispute create(Dispute dispute) {
        checkOrderExists(dispute.getOrderId());
        dispute.setId(null); // l'id est toujours généré par la base
        return repository.save(dispute);
    }

    @Transactional(readOnly = true)
    public List<Dispute> findAll() {
        return repository.findAll();
    }

    @Transactional(readOnly = true)
    public Dispute findById(Long id) {
        return repository.findById(id).orElseThrow(() -> new DisputeNotFoundException(id));
    }

    public Dispute update(Long id, Dispute data) {
        Dispute existing = findById(id);
        // On ne rappelle le service order que si la commande change
        if (!existing.getOrderId().equals(data.getOrderId())) {
            checkOrderExists(data.getOrderId());
        }
        existing.setOrderId(data.getOrderId());
        existing.setCustomerId(data.getCustomerId());
        existing.setVendorId(data.getVendorId());
        existing.setReason(data.getReason());
        existing.setDescription(data.getDescription());
        if (data.getStatus() != null) {
            existing.setStatus(data.getStatus());
        }
        return repository.save(existing);
    }

    public void delete(Long id) {
        Dispute existing = findById(id);
        repository.delete(existing);
    }

    private void checkOrderExists(Long orderId) {
        try {
            orderClient.findById(orderId);
        } catch (FeignException.NotFound ex) {
            throw new OrderNotFoundException(orderId);
        } catch (FeignException ex) {
            throw new OrderServiceUnavailableException(ex);
        }
    }
}
