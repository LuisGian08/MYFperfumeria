package com.myf.inventory.service;

import com.myf.inventory.config.RabbitConfig;
import com.myf.inventory.dto.*;
import com.myf.inventory.entity.*;
import com.myf.inventory.event.StockLowEvent;
import com.myf.inventory.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import java.util.List;

@Service
public class InventarioService {
    private static final Logger log=LoggerFactory.getLogger(InventarioService.class);
    private final InventarioRepository repo; private final MovimientoRepository movs; private final RabbitTemplate rabbit; private final JsonMapper json;
    public InventarioService(InventarioRepository repo,MovimientoRepository movs,RabbitTemplate rabbit,JsonMapper json){this.repo=repo;this.movs=movs;this.rabbit=rabbit;this.json=json;}
    public List<Inventario> listar(){return repo.findAll();}
    public List<MovimientoInventario> movimientos(){return movs.findTop100ByOrderByFechaMovimientoDesc();}
    public List<MovimientoInventario> movimientos(Long productoId){return movs.findByProductoIdOrderByFechaMovimientoDesc(productoId);}
    public Inventario obtener(Long productoId){return repo.findByProductoId(productoId).orElseThrow(()->new IllegalArgumentException("Inventario no configurado para el producto"));}

    @Transactional public Inventario configurar(Long productoId,StockConfigRequest r){var old=repo.findByProductoId(productoId);Inventario i=old.orElseGet(()->nuevo(productoId));StockSnapshot before=old.map(this::snapshot).orElse(null);int previousUnits=i.getStockActual(),previousMl=i.getVolumenDecantMl();if(r.stockActual()!=null)i.setStockActual(r.stockActual());if(r.volumenDecantMl()!=null)i.setVolumenDecantMl(r.volumenDecantMl());i=repo.save(i);recordAdjustment(productoId,i.getStockActual()-previousUnits,"UND",r.costoUnitarioUnd(),r.usuarioId());recordAdjustment(productoId,i.getVolumenDecantMl()-previousMl,"ML",r.costoUnitarioMl(),r.usuarioId());verificar(i,before);return i;}
    @Transactional public Inventario entrada(Long id,MovimientoRequest r){var old=repo.findByProductoId(id);Inventario i=old.orElseGet(()->nuevo(id));StockSnapshot before=old.map(this::snapshot).orElse(null);i.setStockActual(i.getStockActual()+r.cantidad());i=repo.save(i);movimiento(id,"ENTRADACOMPRA",r.cantidad(),"UND",r.motivo(),r.usuarioId(),r.referenciaVentaId(),r.presentacionId(),r.costoUnitario());verificar(i,before);return i;}
    @Transactional public Inventario salida(Long id,MovimientoRequest r){Inventario i=obtener(id);StockSnapshot before=snapshot(i);if(i.getStockActual()<r.cantidad())throw new IllegalArgumentException("Stock insuficiente");i.setStockActual(i.getStockActual()-r.cantidad());i=repo.save(i);movimiento(id,"SALIDAVENTA",r.cantidad(),"UND",r.motivo(),r.usuarioId(),r.referenciaVentaId(),r.presentacionId(),r.costoUnitario());verificar(i,before);return i;}
    @Transactional public Inventario entradaDecant(Long id,MovimientoDecantRequest r){var old=repo.findByProductoId(id);Inventario i=old.orElseGet(()->nuevo(id));StockSnapshot before=old.map(this::snapshot).orElse(null);i.setVolumenDecantMl(i.getVolumenDecantMl()+r.mililitros());i=repo.save(i);movimiento(id,"ENTRADACOMPRA",r.mililitros(),"ML",r.motivo(),r.usuarioId(),r.referenciaVentaId(),r.presentacionId(),r.costoUnitario());verificar(i,before);return i;}
    @Transactional public Inventario salidaDecant(Long id,MovimientoDecantRequest r){Inventario i=obtener(id);StockSnapshot before=snapshot(i);if(i.getVolumenDecantMl()<r.mililitros())throw new IllegalArgumentException("Volumen insuficiente para decant");i.setVolumenDecantMl(i.getVolumenDecantMl()-r.mililitros());i=repo.save(i);movimiento(id,"SALIDAVENTA",r.mililitros(),"ML",r.motivo(),r.usuarioId(),r.referenciaVentaId(),r.presentacionId(),r.costoUnitario());verificar(i,before);return i;}
    @Transactional public Inventario ajustarBotellas(Long id,MovimientoRequest r,boolean positivo){return ajustar(id,r.cantidad(),positivo,"UND",r.motivo(),r.usuarioId(),r.referenciaVentaId(),r.presentacionId(),r.costoUnitario());}
    @Transactional public Inventario ajustarMililitros(Long id,MovimientoDecantRequest r,boolean positivo){return ajustar(id,r.mililitros(),positivo,"ML",r.motivo(),r.usuarioId(),r.referenciaVentaId(),r.presentacionId(),r.costoUnitario());}
    @Transactional public Inventario abrirBotellaParaDecants(Long id,AbrirBotellaRequest r){Inventario i=obtener(id);StockSnapshot before=snapshot(i);if(i.getStockActual()<1)throw new IllegalArgumentException("No hay botellas cerradas disponibles para abrir");i.setStockActual(i.getStockActual()-1);i.setVolumenDecantMl(i.getVolumenDecantMl()+r.mililitros());i=repo.save(i);String motivo=r.motivo()==null||r.motivo().isBlank()?"Botella abierta para decants":r.motivo();movimiento(id,"APERTURABOTELLA",1,"UND",motivo,r.usuarioId(),null,null,null);movimiento(id,"AJUSTEPOSITIVO",r.mililitros(),"ML",motivo,r.usuarioId(),null,null,null);verificar(i,before);return i;}

    private Inventario ajustar(Long id,int amount,boolean positive,String unit,String reason,Long userId,Long saleId,Long presentationId,BigDecimal cost){var old=repo.findByProductoId(id);Inventario i=old.orElseGet(()->nuevo(id));StockSnapshot before=old.map(this::snapshot).orElse(null);int current="UND".equals(unit)?i.getStockActual():i.getVolumenDecantMl();if(!positive&&current<amount)throw new IllegalArgumentException("Existencia insuficiente para el ajuste");if("UND".equals(unit))i.setStockActual(current+(positive?amount:-amount));else i.setVolumenDecantMl(current+(positive?amount:-amount));i=repo.save(i);movimiento(id,positive?"AJUSTEPOSITIVO":"AJUSTENEGATIVO",amount,unit,reason,userId,saleId,presentationId,cost);verificar(i,before);return i;}
    private Inventario nuevo(Long id){Inventario i=new Inventario();i.setProductoId(id);return i;}
    private void movimiento(Long id,String type,int amount,String unit,String reason,Long userId,Long saleId,Long presentationId,BigDecimal cost){MovimientoInventario m=new MovimientoInventario();m.setProductoId(id);m.setTipoMovimiento(type);m.setCantidad(amount);m.setUnidad(unit);m.setMotivo(reason);m.setUsuarioId(userId);m.setReferenciaVentaId(saleId);m.setPresentacionId(presentationId);m.setCostoUnitario(cost);movs.save(m);}
    private void recordAdjustment(Long id,int delta,String unit,BigDecimal cost,Long usuarioId){if(delta!=0)movimiento(id,delta>0?"AJUSTEPOSITIVO":"AJUSTENEGATIVO",Math.abs(delta),unit,"Ajuste manual de inventario",usuarioId,null,null,cost);}
    private StockSnapshot snapshot(Inventario i){return new StockSnapshot(i.getStockActual(),i.getVolumenDecantMl());}
    private void verificar(Inventario i,StockSnapshot previous){
        if(i.getStockActual()<=InventoryThresholds.BOTTLE_MINIMUM)publish("stock.low",new StockLowEvent(i.getProductoId(),i.getStockActual(),InventoryThresholds.BOTTLE_MINIMUM,"STOCKDEBOTELLABAJO","UND","Producto "+i.getProductoId()+" con "+i.getStockActual()+" botellas disponibles"));
        else if(previous!=null&&previous.stockActual()<=InventoryThresholds.BOTTLE_MINIMUM)publish("stock.recovered",new StockLowEvent(i.getProductoId(),i.getStockActual(),InventoryThresholds.BOTTLE_MINIMUM,"RECUPERADO","UND","Stock de botellas recuperado"));
        if(i.getVolumenDecantMl()<=InventoryThresholds.DECANT_ML_MINIMUM)publish("stock.low",new StockLowEvent(i.getProductoId(),i.getVolumenDecantMl(),InventoryThresholds.DECANT_ML_MINIMUM,"VOLUMENBAJODECANT","ML","Producto "+i.getProductoId()+" con "+i.getVolumenDecantMl()+" ml para decants"));
        else if(previous!=null&&previous.volumenDecantMl()<=InventoryThresholds.DECANT_ML_MINIMUM)publish("stock.recovered",new StockLowEvent(i.getProductoId(),i.getVolumenDecantMl(),InventoryThresholds.DECANT_ML_MINIMUM,"RECUPERADO","ML","Volumen de decants recuperado"));
    }
    private void publish(String key,StockLowEvent event){try{rabbit.convertAndSend(RabbitConfig.EXCHANGE,key,json.writeValueAsString(event));}catch(Exception e){log.warn("No se pudo publicar evento {}: {}",key,e.getMessage());}}
    private record StockSnapshot(Integer stockActual,Integer volumenDecantMl){}
}
