package com.api.crud.repositories;

import com.api.crud.models.entity.ReplacementShipment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReplacementShipmentDao extends JpaRepository<ReplacementShipment, Long> {

    @Query("select r from ReplacementShipment r where r.item.order.idOrder = :orderId order by r.id desc")
    List<ReplacementShipment> findByOrderId(@Param("orderId") Long orderId);
}
