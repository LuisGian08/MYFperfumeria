package com.myf.inventory.repository;

import com.myf.inventory.entity.PedidoCompra;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PedidoCompraRepository extends JpaRepository<PedidoCompra, Long> {
    List<PedidoCompra> findTop100ByOrderByFechaPedidoDesc();
}
