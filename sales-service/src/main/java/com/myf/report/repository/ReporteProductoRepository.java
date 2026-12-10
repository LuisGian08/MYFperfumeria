package com.myf.report.repository;
import com.myf.report.entity.ReporteProductoVendido;
import com.myf.report.dto.ReporteProductoAgrupado;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.time.LocalDate;
import java.util.*;
public interface ReporteProductoRepository extends JpaRepository<ReporteProductoVendido,Long>{
 Optional<ReporteProductoVendido> findByFechaAndPresentacionId(LocalDate fecha,Long presentacionId);
 List<ReporteProductoVendido> findByFechaOrderByCantidadVendidaDesc(LocalDate fecha);
 List<ReporteProductoVendido> findTop10ByOrderByCantidadVendidaDesc();
 @Query("select new com.myf.report.dto.ReporteProductoAgrupado(r.productoId, max(r.nombreProducto), "
         + "sum(r.cantidadVendida), sum(r.totalVendido)) from ReporteProductoVendido r "
         + "group by r.productoId order by sum(r.cantidadVendida) desc")
 List<ReporteProductoAgrupado> findTopGroupedByProduct(Pageable pageable);
}
