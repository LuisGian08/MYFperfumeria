package com.myf.inventory.repository;

import com.myf.inventory.entity.StockAtomizador;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface StockAtomizadorRepository extends JpaRepository<StockAtomizador, Long> {
    Optional<StockAtomizador> findByTipo(String tipo);
}
