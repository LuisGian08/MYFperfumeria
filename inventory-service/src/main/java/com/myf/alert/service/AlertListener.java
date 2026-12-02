package com.myf.alert.service;
import com.myf.inventory.config.RabbitConfig;
import com.myf.alert.entity.AlertaStock;
import com.myf.alert.event.StockLowEvent;
import com.myf.alert.event.BottleOpenedEvent;
import com.myf.alert.repository.AlertaRepository;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import java.time.LocalDateTime;

@Service
public class AlertListener {
 private final AlertaRepository repo; private final JsonMapper json;
 public AlertListener(AlertaRepository repo,JsonMapper json){this.repo=repo;this.json=json;}

 @RabbitListener(queues=RabbitConfig.LOW_QUEUE)
 @Transactional("alertTransactionManager")
 public void low(String payload) throws Exception {
  StockLowEvent e=json.readValue(payload,StockLowEvent.class);
  AlertaStock a=repo.findFirstByProductoIdAndUnidadAndEstadoAndTipoOrderByFechaAlertaDesc(e.productoId(),e.unidad(),"PENDIENTE",e.tipo())
          .orElseGet(AlertaStock::new);
  a.setProductoId(e.productoId());a.setTipo(e.tipo());a.setStockActual(e.stockActual());a.setStockMinimo(e.stockMinimo());
  a.setUnidad(e.unidad());a.setMensaje(e.mensaje());a.setEstado("PENDIENTE");repo.save(a);
 }

 @RabbitListener(queues=RabbitConfig.RECOVERY_QUEUE)
 @Transactional("alertTransactionManager")
 public void recovered(String payload) throws Exception {
  StockLowEvent e=json.readValue(payload,StockLowEvent.class);
  String tipo="UND".equals(e.unidad())?"STOCKDEBOTELLABAJO":"VOLUMENBAJODECANT";
  repo.findFirstByProductoIdAndUnidadAndEstadoAndTipoOrderByFechaAlertaDesc(e.productoId(),e.unidad(),"PENDIENTE",tipo).ifPresent(a->{
   a.setEstado("ATENDIDA");a.setFechaAtendida(LocalDateTime.now());repo.save(a);
  });
 }

 @RabbitListener(queues=RabbitConfig.BOTTLE_OPENED_QUEUE)
 @Transactional("alertTransactionManager")
 public void bottleOpened(String payload) throws Exception {
  BottleOpenedEvent e=json.readValue(payload,BottleOpenedEvent.class);
  AlertaStock a=new AlertaStock();
  a.setProductoId(e.productoId());a.setTipo("APERTURABOTELLA");a.setStockActual(e.botellasAbiertas());
  a.setStockMinimo(0);a.setUnidad("UND");a.setMensaje(e.mensaje());a.setEstado("PENDIENTE");
  repo.save(a);
 }
}
