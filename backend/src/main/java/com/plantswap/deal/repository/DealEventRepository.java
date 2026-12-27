package com.plantswap.deal.repository;

import com.plantswap.deal.domain.DealEvent;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DealEventRepository extends JpaRepository<DealEvent, Long> {

    List<DealEvent> findByDealIdOrderById(Long dealId);

    long countByDealId(Long dealId);
}
