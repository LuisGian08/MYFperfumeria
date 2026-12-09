package com.myf.inventory.service;

import com.myf.inventory.config.RabbitConfig;
import com.myf.inventory.dto.*;
import com.myf.inventory.entity.*;
import com.myf.alert.event.BottleOpenedEvent;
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
    private final InventarioRepository repo; private final MovimientoRepository movs; private final StockAtomizadorRepository atomizadores;
    private final MovimientoAtomizadorRepository movimientosAtomizador; private final RabbitTemplate rabbit; private final JsonMapper json;
    public InventarioService(InventarioRepository repo,MovimientoRepository movs,StockAtomizadorRepository atomizadores,
                             MovimientoAtomizadorRepository movimientosAtomizador,RabbitTemplate rabbit,JsonMapper json){
        this.repo=repo;this.movs=movs;this.atomizadores=atomizadores;this.movimientosAtomizador=movimientosAtomizador;
        this.rabbit=rabbit;this.json=json;
    }
    public List<Inventario> listar(){return repo.findAll();}
    public List<DisponibilidadPublicaDto> disponibilidadPublica(){
        return repo.findAll().stream()
                .map(i -> new DisponibilidadPublicaDto(i.getProductoId(), i.getStockActual(),
                        i.getStockDecant10(), i.getStockDecant5(), i.getVolumenDecantMl()))
                .toList();
    }
    public List<MovimientoInventario> movimientos(){return movs.findTop100ByOrderByFechaMovimientoDesc();}
    public List<MovimientoInventario> movimientos(Long productoId){return movs.findByProductoIdOrderByFechaMovimientoDesc(productoId);}
    public Inventario obtener(Long productoId){return repo.findByProductoId(productoId).orElseThrow(()->new IllegalArgumentException("Inventario no configurado para el producto"));}

    @Transactional public Inventario configurar(Long productoId,StockConfigRequest r){var old=repo.findByProductoId(productoId);Inventario i=old.orElseGet(()->nuevo(productoId));StockSnapshot before=old.map(this::snapshot).orElse(null);int previousUnits=i.getStockActual(),previousMl=i.getVolumenDecantMl();if(r.stockActual()!=null)i.setStockActual(r.stockActual());if(r.volumenDecantMl()!=null)i.setVolumenDecantMl(r.volumenDecantMl());i=repo.save(i);String motivo=reason(r.motivo(),"Ajuste manual de inventario");recordAdjustment(productoId,i.getStockActual()-previousUnits,"UND",motivo,null,r.usuarioId(),null,r.costoUnitarioUnd());recordAdjustment(productoId,i.getVolumenDecantMl()-previousMl,"ML",motivo,null,r.usuarioId(),null,r.costoUnitarioMl());verificar(i,before);return i;}
    @Transactional public Inventario ajustarGeneral(Long productoId,AjusteGeneralRequest r){
        if(r.motivo()==null||r.motivo().isBlank())throw new IllegalArgumentException("Debes indicar el motivo del ajuste general");
        var old=repo.findByProductoId(productoId);Inventario i=old.orElseGet(()->nuevo(productoId));StockSnapshot before=old.map(this::snapshot).orElse(null);
        int previousBottles=i.getStockActual(),previous10=i.getStockDecant10(),previous5=i.getStockDecant5(),previousMl=i.getVolumenDecantMl();
        i.setStockActual(r.stockActual());i.setStockDecant10(r.stockDecant10());i.setStockDecant5(r.stockDecant5());i.setVolumenDecantMl(r.volumenDecantMl());i=repo.save(i);
        String motivo=r.motivo().trim();
        recordAdjustment(productoId,i.getStockActual()-previousBottles,"UND",motivo,r.presentacionBotellaId(),r.usuarioId(),null,r.costoUnitarioUnd());
        recordAdjustment(productoId,i.getStockDecant10()-previous10,"UND",motivo,r.presentacionDecant10Id(),r.usuarioId(),null,r.costoUnitarioDecant10());
        recordAdjustment(productoId,i.getStockDecant5()-previous5,"UND",motivo,r.presentacionDecant5Id(),r.usuarioId(),null,r.costoUnitarioDecant5());
        recordAdjustment(productoId,i.getVolumenDecantMl()-previousMl,"ML",motivo,null,r.usuarioId(),null,r.costoUnitarioMl());
        verificar(i,before);return i;
    }
    @Transactional public Inventario entrada(Long id,MovimientoRequest r){var old=repo.findByProductoId(id);Inventario i=old.orElseGet(()->nuevo(id));StockSnapshot before=old.map(this::snapshot).orElse(null);i.setStockActual(i.getStockActual()+r.cantidad());i=repo.save(i);movimiento(id,"ENTRADACOMPRA",r.cantidad(),"UND",r.motivo(),r.usuarioId(),r.referenciaVentaId(),r.presentacionId(),r.costoUnitario());verificar(i,before);return i;}
    @Transactional public Inventario salida(Long id,MovimientoRequest r){Inventario i=obtener(id);StockSnapshot before=snapshot(i);if(i.getStockActual()<r.cantidad())throw new IllegalArgumentException("Stock insuficiente");i.setStockActual(i.getStockActual()-r.cantidad());i=repo.save(i);movimiento(id,"SALIDAVENTA",r.cantidad(),"UND",r.motivo(),r.usuarioId(),r.referenciaVentaId(),r.presentacionId(),r.costoUnitario());verificar(i,before);return i;}
    @Transactional public Inventario entradaDecant(Long id,MovimientoDecantRequest r){var old=repo.findByProductoId(id);Inventario i=old.orElseGet(()->nuevo(id));StockSnapshot before=old.map(this::snapshot).orElse(null);i.setVolumenDecantMl(i.getVolumenDecantMl()+r.mililitros());i=repo.save(i);movimiento(id,"ENTRADACOMPRA",r.mililitros(),"ML",r.motivo(),r.usuarioId(),r.referenciaVentaId(),r.presentacionId(),r.costoUnitario());verificar(i,before);return i;}
    @Transactional public Inventario salidaDecant(Long id,MovimientoDecantRequest r){Inventario i=obtener(id);StockSnapshot before=snapshot(i);if(i.getVolumenDecantMl()<r.mililitros())throw new IllegalArgumentException("Volumen insuficiente para decant");i.setVolumenDecantMl(i.getVolumenDecantMl()-r.mililitros());i=repo.save(i);movimiento(id,"SALIDAVENTA",r.mililitros(),"ML",r.motivo(),r.usuarioId(),r.referenciaVentaId(),r.presentacionId(),r.costoUnitario());verificar(i,before);return i;}
    @Transactional public Inventario salidaDecantVenta(Long id,VentaDecantRequest r){
        Inventario i=obtener(id);StockSnapshot before=snapshot(i);
        if(r.mililitros()<1||r.botellaMl()<1)throw new IllegalArgumentException("El volumen de decant y de botella debe ser mayor que cero");
        int unitMl=decantUnitMl(r.tipoPresentacion());
        if(Math.multiplyExact(r.cantidadDecants(),unitMl)!=r.mililitros())throw new IllegalArgumentException("La cantidad y el volumen solicitado de decants no coinciden");
        int stockDecants=decantStock(i,r.tipoPresentacion());
        int fromPreparedStock=Math.min(stockDecants,r.cantidadDecants());
        int toPrepare=r.cantidadDecants()-fromPreparedStock;
        int millilitersFromFreeStock=Math.multiplyExact(toPrepare,unitMl);
        int abrir=0,volumenAbierto=0;
        if(i.getVolumenDecantMl()<millilitersFromFreeStock){
            int faltante=millilitersFromFreeStock-i.getVolumenDecantMl();
            abrir=Math.toIntExact(((long)faltante+r.botellaMl()-1)/r.botellaMl());
            if(i.getStockActual()<abrir)throw new IllegalArgumentException("Volumen insuficiente y no hay botellas selladas suficientes para abrir");
            volumenAbierto=Math.multiplyExact(abrir,r.botellaMl());
        }
        String tipoAtomizador="DECANT_10ML".equals(r.tipoPresentacion())
                ?InventoryCostRules.FRASCO_10ML:InventoryCostRules.FRASCO_5ML;
        StockAtomizador atomizador=null;
        if(toPrepare>0){
            atomizador=atomizadores.findByTipo(tipoAtomizador).orElseThrow(
                    ()->new IllegalArgumentException("No hay frascos atomizadores disponibles para preparar esos decants"));
            if(atomizador.getCantidad()<toPrepare)throw new IllegalArgumentException(
                    "Frascos atomizadores insuficientes: hay "+atomizador.getCantidad()+
                            " disponible(s) y se necesitan "+toPrepare);
        }
        String motivo=r.motivo()==null||r.motivo().isBlank()?"Venta de decant":r.motivo();
        BottleOpenedEvent openedEvent=null;
        if(abrir>0){
            i.setStockActual(i.getStockActual()-abrir);
            i.setVolumenDecantMl(Math.addExact(i.getVolumenDecantMl(),volumenAbierto));
        }
        setDecantStock(i,r.tipoPresentacion(),stockDecants-fromPreparedStock);
        if(fromPreparedStock>0)movimiento(id,"SALIDAVENTA",fromPreparedStock,"UND",motivo,r.usuarioId(),r.referenciaVentaId(),r.presentacionId(),r.costoUnitario());
        if(abrir>0){
            String detalle="Se abrió "+abrir+(abrir==1?" botella":" botellas")+" del producto #"+id+
                    " ("+r.botellaMl()+" ml c/u)"+(r.referenciaVentaId()==null?" para decants":" para la venta #"+r.referenciaVentaId());
            movimiento(id,"APERTURABOTELLA",abrir,"UND",detalle,r.usuarioId(),r.referenciaVentaId(),r.presentacionId(),null);
            movimiento(id,"AJUSTEPOSITIVO",volumenAbierto,"ML",detalle,r.usuarioId(),r.referenciaVentaId(),r.presentacionId(),null);
            openedEvent=new BottleOpenedEvent(id,abrir,r.botellaMl(),r.referenciaVentaId(),detalle);
        }
        if(millilitersFromFreeStock>0){
            i.setVolumenDecantMl(i.getVolumenDecantMl()-millilitersFromFreeStock);
            movimiento(id,"SALIDAVENTA",millilitersFromFreeStock,"ML",motivo,r.usuarioId(),r.referenciaVentaId(),r.presentacionId(),r.costoUnitario());
        }
        i=repo.save(i);
        if(atomizador!=null){
            atomizador.setCantidad(atomizador.getCantidad()-toPrepare);
            atomizadores.save(atomizador);
            MovimientoAtomizador movimientoAtomizador=new MovimientoAtomizador();
            movimientoAtomizador.setTipo(tipoAtomizador);
            movimientoAtomizador.setTipoMovimiento("CONSUMO_PREPARACION");
            movimientoAtomizador.setCantidad(toPrepare);
            movimientoAtomizador.setCostoUnitario(InventoryCostRules.costoAtomizador(tipoAtomizador));
            movimientoAtomizador.setUsuarioId(r.usuarioId());
            movimientoAtomizador.setMotivo(motivo);
            movimientosAtomizador.save(movimientoAtomizador);
        }
        if(openedEvent!=null)publishOpened(openedEvent);
        verificar(i,before);
        return i;
    }
    @Transactional public Inventario ingresarStockDecant(Long id,StockDecantRequest r){
        Inventario i=obtener(id);StockSnapshot before=snapshot(i);int unitMl=decantUnitMl(r.tipoPresentacion());
        int milliliters=Math.multiplyExact(r.cantidad(),unitMl);
        if(i.getVolumenDecantMl()<milliliters)throw new IllegalArgumentException("Mililitros libres insuficientes para preparar esos decants");
        String tipoAtomizador="DECANT_10ML".equals(r.tipoPresentacion())
                ?InventoryCostRules.FRASCO_10ML:InventoryCostRules.FRASCO_5ML;
        StockAtomizador atomizador=atomizadores.findByTipo(tipoAtomizador).orElseThrow(
                ()->new IllegalArgumentException("No hay frascos atomizadores disponibles para preparar esos decants"));
        if(atomizador.getCantidad()<r.cantidad())throw new IllegalArgumentException(
                "Frascos atomizadores insuficientes: hay "+atomizador.getCantidad()+" disponible(s) y se necesitan "+r.cantidad());
        int current=decantStock(i,r.tipoPresentacion());int next=Math.addExact(current,r.cantidad());
        atomizador.setCantidad(atomizador.getCantidad()-r.cantidad());
        atomizadores.save(atomizador);
        i.setVolumenDecantMl(i.getVolumenDecantMl()-milliliters);setDecantStock(i,r.tipoPresentacion(),next);i=repo.save(i);
        String motivo=reason(r.motivo(),"Stock de decants preparado");
        movimiento(id,"AJUSTENEGATIVO",milliliters,"ML",motivo,r.usuarioId(),null,r.presentacionId(),r.costoUnitarioMl());
        movimiento(id,"AJUSTEPOSITIVO",r.cantidad(),"UND",motivo,r.usuarioId(),null,r.presentacionId(),r.costoUnitarioDecant());
        MovimientoAtomizador movimientoAtomizador=new MovimientoAtomizador();
        movimientoAtomizador.setTipo(tipoAtomizador);
        movimientoAtomizador.setTipoMovimiento("CONSUMO_PREPARACION");
        movimientoAtomizador.setCantidad(r.cantidad());
        movimientoAtomizador.setCostoUnitario(InventoryCostRules.costoAtomizador(tipoAtomizador));
        movimientoAtomizador.setUsuarioId(r.usuarioId());
        movimientoAtomizador.setMotivo(motivo);
        movimientosAtomizador.save(movimientoAtomizador);
        verificar(i,before);return i;
    }
    @Transactional public Inventario ajustarStockDecant(Long id,StockDecantRequest r,boolean positivo){
        Inventario i=obtener(id);StockSnapshot before=snapshot(i);int current=decantStock(i,r.tipoPresentacion());
        if(!positivo&&current<r.cantidad())throw new IllegalArgumentException("Stock insuficiente de "+r.tipoPresentacion());
        int next=positivo?Math.addExact(current,r.cantidad()):current-r.cantidad();setDecantStock(i,r.tipoPresentacion(),next);i=repo.save(i);
        movimiento(id,positivo?"AJUSTEPOSITIVO":"AJUSTENEGATIVO",r.cantidad(),"UND",reason(r.motivo(),"Ajuste de stock de decants"),r.usuarioId(),r.referenciaVentaId(),r.presentacionId(),r.costoUnitarioDecant());
        verificar(i,before);return i;
    }
    @Transactional public Inventario ajustarBotellas(Long id,MovimientoRequest r,boolean positivo){return ajustar(id,r.cantidad(),positivo,"UND",r.motivo(),r.usuarioId(),r.referenciaVentaId(),r.presentacionId(),r.costoUnitario());}
    @Transactional public Inventario ajustarMililitros(Long id,MovimientoDecantRequest r,boolean positivo){return ajustar(id,r.mililitros(),positivo,"ML",r.motivo(),r.usuarioId(),r.referenciaVentaId(),r.presentacionId(),r.costoUnitario());}
    @Transactional public Inventario abrirBotellaParaDecants(Long id,AbrirBotellaRequest r){Inventario i=obtener(id);StockSnapshot before=snapshot(i);if(i.getStockActual()<1)throw new IllegalArgumentException("No hay botellas cerradas disponibles para abrir");i.setStockActual(i.getStockActual()-1);i.setVolumenDecantMl(i.getVolumenDecantMl()+r.mililitros());i=repo.save(i);String motivo=r.motivo()==null||r.motivo().isBlank()?"Botella abierta para decants":r.motivo();movimiento(id,"APERTURABOTELLA",1,"UND",motivo,r.usuarioId(),null,null,null);movimiento(id,"AJUSTEPOSITIVO",r.mililitros(),"ML",motivo,r.usuarioId(),null,null,null);verificar(i,before);return i;}

    private Inventario ajustar(Long id,int amount,boolean positive,String unit,String reason,Long userId,Long saleId,Long presentationId,BigDecimal cost){var old=repo.findByProductoId(id);Inventario i=old.orElseGet(()->nuevo(id));StockSnapshot before=old.map(this::snapshot).orElse(null);int current="UND".equals(unit)?i.getStockActual():i.getVolumenDecantMl();if(!positive&&current<amount)throw new IllegalArgumentException("Existencia insuficiente para el ajuste");if("UND".equals(unit))i.setStockActual(current+(positive?amount:-amount));else i.setVolumenDecantMl(current+(positive?amount:-amount));i=repo.save(i);movimiento(id,positive?"AJUSTEPOSITIVO":"AJUSTENEGATIVO",amount,unit,reason,userId,saleId,presentationId,cost);verificar(i,before);return i;}
    private Inventario nuevo(Long id){Inventario i=new Inventario();i.setProductoId(id);return i;}
    private void movimiento(Long id,String type,int amount,String unit,String reason,Long userId,Long saleId,Long presentationId,BigDecimal cost){MovimientoInventario m=new MovimientoInventario();m.setProductoId(id);m.setTipoMovimiento(type);m.setCantidad(amount);m.setUnidad(unit);m.setMotivo(reason);m.setUsuarioId(userId);m.setReferenciaVentaId(saleId);m.setPresentacionId(presentationId);m.setCostoUnitario(cost);movs.save(m);}
    private void recordAdjustment(Long id,int delta,String unit,String motivo,Long presentacionId,Long usuarioId,Long saleId,BigDecimal cost){if(delta!=0)movimiento(id,delta>0?"AJUSTEPOSITIVO":"AJUSTENEGATIVO",Math.abs(delta),unit,motivo,usuarioId,saleId,presentacionId,cost);}
    private int decantUnitMl(String tipo){return switch(tipo==null?"":tipo){case "DECANT_10ML"->10;case "DECANT_5ML"->5;default->throw new IllegalArgumentException("Tipo de decant no válido");};}
    private int decantStock(Inventario i,String tipo){return "DECANT_10ML".equals(tipo)?i.getStockDecant10():"DECANT_5ML".equals(tipo)?i.getStockDecant5():invalidDecantType();}
    private int invalidDecantType(){throw new IllegalArgumentException("Tipo de decant no válido");}
    private void setDecantStock(Inventario i,String tipo,int quantity){if("DECANT_10ML".equals(tipo))i.setStockDecant10(quantity);else if("DECANT_5ML".equals(tipo))i.setStockDecant5(quantity);else invalidDecantType();}
    private String reason(String provided,String fallback){return provided==null||provided.isBlank()?fallback:provided.trim();}
    private StockSnapshot snapshot(Inventario i){return new StockSnapshot(i.getStockActual(),i.getVolumenDecantMl());}
    private void verificar(Inventario i,StockSnapshot previous){
        if(i.getStockActual()<=InventoryThresholds.BOTTLE_MINIMUM)publish("stock.low",new StockLowEvent(i.getProductoId(),i.getStockActual(),InventoryThresholds.BOTTLE_MINIMUM,"STOCKDEBOTELLABAJO","UND","Producto "+i.getProductoId()+" con "+i.getStockActual()+" botellas disponibles"));
        else if(previous!=null&&previous.stockActual()<=InventoryThresholds.BOTTLE_MINIMUM)publish("stock.recovered",new StockLowEvent(i.getProductoId(),i.getStockActual(),InventoryThresholds.BOTTLE_MINIMUM,"RECUPERADO","UND","Stock de botellas recuperado"));
        if(i.getVolumenDecantMl()<=InventoryThresholds.DECANT_ML_MINIMUM)publish("stock.low",new StockLowEvent(i.getProductoId(),i.getVolumenDecantMl(),InventoryThresholds.DECANT_ML_MINIMUM,"VOLUMENBAJODECANT","ML","Producto "+i.getProductoId()+" con "+i.getVolumenDecantMl()+" ml para decants"));
        else if(previous!=null&&previous.volumenDecantMl()<=InventoryThresholds.DECANT_ML_MINIMUM)publish("stock.recovered",new StockLowEvent(i.getProductoId(),i.getVolumenDecantMl(),InventoryThresholds.DECANT_ML_MINIMUM,"RECUPERADO","ML","Volumen de decants recuperado"));
    }
    private void publish(String key,StockLowEvent event){try{rabbit.convertAndSend(RabbitConfig.EXCHANGE,key,json.writeValueAsString(event));}catch(Exception e){log.warn("No se pudo publicar evento {}: {}",key,e.getMessage());}}
    private void publishOpened(BottleOpenedEvent event){try{rabbit.convertAndSend(RabbitConfig.EXCHANGE,"inventory.bottle-opened",json.writeValueAsString(event));}catch(Exception e){log.warn("No se pudo publicar la notificación de apertura para el producto {}: {}",event.productoId(),e.getMessage());}}
    private record StockSnapshot(Integer stockActual,Integer volumenDecantMl){}
}
