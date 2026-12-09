package com.myf.inventory.repository;

import com.myf.inventory.entity.MovimientoAtomizador;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MovimientoAtomizadorRepository extends JpaRepository<MovimientoAtomizador, Long> {
    List<MovimientoAtomizador> findAllByOrderByFechaMovimientoDesc();
}
