package com.myf.sales.service;

import com.myf.sales.config.RabbitConfig;
import com.myf.sales.dto.*;
import com.myf.sales.entity.*;
import com.myf.sales.event.SaleCreatedEvent;
import com.myf.sales.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class VentaService {
 private static final Logger log=LoggerFactory.getLogger(VentaService.class);
 private final VentaRepository repo; private final RestClient client;
 private final RabbitTemplate rabbit; private final JsonMapper json; private final String productUrl,inventoryUrl;

 public VentaService(VentaRepository repo,RestClient.Builder builder,RabbitTemplate rabbit,JsonMapper json,
                     @Value("${services.product-url}") String productUrl,@Value("${services.inventory-url}") String inventoryUrl){
  this.repo=repo;this.client=builder.build();this.rabbit=rabbit;this.json=json;this.productUrl=productUrl;this.inventoryUrl=inventoryUrl;
 }

 public List<Venta> listar(){return repo.findAllByOrderByFechaVentaDesc();}
 public List<Venta> listarPorUsuario(Long usuarioId){return repo.findByUsuarioIdOrderByFechaVentaDesc(usuarioId);}
 public Venta obtener(Long id){return repo.findById(id).orElseThrow(()->new IllegalArgumentException("Venta no encontrada"));}
 public void validarAccesoVenta(Long ventaId,Long usuarioId,String rol){Venta venta=obtener(ventaId);if("CLIENTE".equals(rol)&&!Objects.equals(venta.getUsuarioId(),usuarioId))throw new IllegalArgumentException("El pedido no pertenece al usuario autenticado");if(!"CLIENTE".equals(rol)&&!"ADMIN".equals(rol))throw new IllegalArgumentException("Rol no autorizado");}
 @Transactional
 public Venta crear(VentaRequest r, boolean checkout, Long usuarioId){
  if(r.items()==null||r.items().isEmpty()) throw new IllegalArgumentException("La venta debe tener productos");
  if(usuarioId==null) throw new IllegalArgumentException("No se pudo identificar el usuario autenticado");
  if(!checkout&&r.cliente()==null) throw new IllegalArgumentException("Debes ingresar los datos del cliente para registrar la venta");
  List<Prepared> prepared=new ArrayList<>(); Map<Long,InventarioDto> inventoryByProduct=new HashMap<>(); BigDecimal subtotal=BigDecimal.ZERO;

  for(VentaRequest.Item item:r.items()){
   ProductoDto p=client.get().uri(productUrl+"/internal/api/productos/"+item.productoId()).retrieve().body(ProductoDto.class);
   if(p==null||!"ACTIVO".equals(p.estado())) throw new IllegalArgumentException("Producto inválido: "+item.productoId());
   ProductoDto.PresentacionDto pr=elegirPresentacion(p,item.presentacionId());
   InventarioDto inv=client.get().uri(inventoryUrl+"/api/inventario/"+item.productoId()).retrieve().body(InventarioDto.class);
   inventoryByProduct.put(item.productoId(),inv);
   BigDecimal line=pr.precio().multiply(BigDecimal.valueOf(item.cantidad()));
   subtotal=subtotal.add(line); prepared.add(new Prepared(p,pr,item.cantidad(),line));
  }
  validarStockAgregado(prepared,inventoryByProduct);

  // El checkout no puede autoconcederse descuentos; los descuentos de ventas administrativas se validan.
  BigDecimal descuento=checkout?BigDecimal.ZERO:(r.descuento()==null?BigDecimal.ZERO:r.descuento());
  if(descuento.compareTo(BigDecimal.ZERO)<0||descuento.compareTo(subtotal)>0) throw new IllegalArgumentException("Descuento inválido");

  Venta v=new Venta();
  v.setUsuarioId(usuarioId);
  if(!checkout){
   VentaRequest.Cliente cliente=r.cliente();
   v.setClienteNombre(cliente.nombre().trim());
   v.setClienteApellido(cliente.apellido().trim());
   v.setClienteDni(cliente.dni().trim());
   v.setClienteCorreo(cliente.correo().trim().toLowerCase(Locale.ROOT));
   v.setClienteTelefono(cliente.telefono().trim());
   v.setClienteDireccion(cliente.direccion()==null||cliente.direccion().isBlank()?null:cliente.direccion().trim());
  }
  v.setMetodoPago(r.metodoPago().toUpperCase()); v.setObservacion(r.observacion());
  String tipoEntrega = checkout?"DELIVERY":r.tipoEntrega()==null?"RECOJO":r.tipoEntrega().toUpperCase(Locale.ROOT);
  String direccionEntrega = r.direccionEntrega()==null?null:r.direccionEntrega().trim();
  if("DELIVERY".equals(tipoEntrega) && checkout && (direccionEntrega==null || direccionEntrega.isBlank())) {
   throw new IllegalArgumentException("La dirección de entrega es obligatoria para delivery");
  }
  v.setTipoEntrega(tipoEntrega);
  v.setDireccionEntrega("DELIVERY".equals(tipoEntrega) && direccionEntrega!=null && !direccionEntrega.isBlank() ? direccionEntrega : null);
  v.setCanal(checkout?"WEB":"ADMIN");
  v.setEstado(checkout?"PENDIENTE":"ENVIANDO");
  v.setEstadoPago(checkout?"PENDIENTE":"PAGADO");
  v.setNumeroVenta("V-"+LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))+"-"+UUID.randomUUID().toString().substring(0,4).toUpperCase());
  v.setSubtotal(subtotal); v.setDescuento(descuento); v.setTotal(subtotal.subtract(descuento));
  for(Prepared x:prepared){
   DetalleVenta d=new DetalleVenta(); d.setProductoId(x.producto.id());d.setPresentacionId(x.presentacion.id());
   d.setNombreProducto(x.producto.nombre());d.setTipoPresentacion(x.presentacion.tipo());d.setVolumenMl(x.presentacion.volumenMl());
   d.setCantidad(x.qty);d.setPrecioUnitario(x.presentacion.precio());d.setSubtotal(x.line);v.addDetalle(d);
  }
  v=repo.save(v);

  List<Prepared> descontados=new ArrayList<>();
  try{
   List<Prepared> discountOrder=new ArrayList<>(prepared);
   discountOrder.sort(Comparator.comparing(x->x.presentacion.tipo().startsWith("DECANT_")));
   for(Prepared x:discountOrder){descontar(v,x);descontados.add(x);}
  }catch(Exception ex){
   for(Prepared x:descontados){try{reintegrar(v,x);}catch(Exception ignored){}}
   throw new IllegalArgumentException("No se pudo completar la venta: "+mensaje(ex));
  }

  publicarVenta(v,prepared);
  if(checkout) publicarSimple("order.created", Map.of("ventaId",v.getId(),"numeroVenta",v.getNumeroVenta(),"total",v.getTotal()));
  return v;
 }

 @Transactional
 public Venta cambiarEstado(Long id,String estado){
  if(estado==null||estado.isBlank()) throw new IllegalArgumentException("Estado de pedido inválido");
  Venta v=obtener(id);
  String nuevo=estado.trim().toUpperCase(Locale.ROOT);
  String actual=v.getEstado()==null?"":v.getEstado().trim().toUpperCase(Locale.ROOT);
  if(actual.equals(nuevo)) return v;
  boolean enEnvio="ENVIANDO".equals(actual)||"PREPARANDO".equals(actual)||"LISTO".equals(actual)
          ||("ADMIN".equalsIgnoreCase(v.getCanal())&&"REGISTRADA".equals(actual));
  boolean transicionPermitida=("CONFIRMADO".equals(actual)&&Set.of("ENVIANDO","CANCELADO").contains(nuevo))
          ||(enEnvio&&Set.of("ENTREGADO","CANCELADO").contains(nuevo));
  if(!transicionPermitida) throw new IllegalArgumentException("Transición de estado no permitida: "+actual+" -> "+nuevo);
  if("CONFIRMADO".equals(actual)&&"ENVIANDO".equals(nuevo)&&!"PAGADO".equalsIgnoreCase(v.getEstadoPago())) {
   throw new IllegalArgumentException("Confirma el pago antes de marcar el pedido como enviando");
  }
  if("CANCELADO".equals(nuevo)&&!Boolean.TRUE.equals(v.getStockReintegrado())){
   reintegrarConCompensacion(v);
   v.setStockReintegrado(true); publicarSimple("order.cancelled",Map.of("ventaId",v.getId(),"numeroVenta",v.getNumeroVenta()));
  }
  v.setEstado(nuevo); return repo.save(v);
 }

 @Transactional
 public Venta cambiarEstadoPago(Long id, String estadoPago){
  if(estadoPago==null||estadoPago.isBlank()) throw new IllegalArgumentException("Estado de pago inválido");
  if(!"PAGADO".equalsIgnoreCase(estadoPago.trim())) {
   throw new IllegalArgumentException("El pago solo puede confirmarse desde el comprobante");
  }
  return confirmarPago(id);
 }

 @Transactional
 public Venta confirmarPago(Long id){
  Venta venta=obtener(id);
  if(!"WEB".equalsIgnoreCase(venta.getCanal())) throw new IllegalArgumentException("Solo se confirma el pago de pedidos de tienda");
  if("CANCELADO".equalsIgnoreCase(venta.getEstado())) throw new IllegalArgumentException("No se puede confirmar el pago de un pedido cancelado");
  if(venta.getComprobanteUrl()==null||venta.getComprobanteUrl().isBlank()) {
   throw new IllegalArgumentException("El pedido no tiene un comprobante para confirmar");
  }
  String estado=venta.getEstado()==null?"":venta.getEstado().trim().toUpperCase(Locale.ROOT);
  if(!Set.of("PENDIENTE","CONFIRMADO").contains(estado)) {
   throw new IllegalArgumentException("El pago solo puede confirmarse mientras el pedido está pendiente");
  }
  if("PAGADO".equalsIgnoreCase(venta.getEstadoPago())&&"CONFIRMADO".equals(estado)) return venta;
  venta.setEstadoPago("PAGADO");
  venta.setEstado("CONFIRMADO");
  return repo.save(venta);
 }

 @Transactional
 public Venta guardarComprobante(Long id, String comprobanteUrl){
  Venta venta=obtener(id);
  if(comprobanteUrl==null||comprobanteUrl.isBlank()) throw new IllegalArgumentException("La URL del comprobante es obligatoria");
  if("CANCELADO".equals(venta.getEstado())) throw new IllegalArgumentException("No se puede agregar un comprobante a un pedido cancelado");
  venta.setComprobanteUrl(comprobanteUrl);
  return repo.save(venta);
 }

 private void reintegrarConCompensacion(Venta v) {
  List<Prepared> reintegrados=new ArrayList<>();
  try{
   for(DetalleVenta d:v.getDetalles()){
    Prepared item=prepararReintegro(d);
    reintegrar(v,item);
    reintegrados.add(item);
   }
  }catch(Exception failure){
   Collections.reverse(reintegrados);
   boolean compensacionCompleta=true;
   for(Prepared item:reintegrados){
    try{descontar(v,item,true);}
    catch(Exception compensationFailure){
     compensacionCompleta=false;
     failure.addSuppressed(compensationFailure);
     log.error("No se pudo compensar el reintegro parcial de la venta {}",v.getNumeroVenta(),compensationFailure);
    }
   }
   String message=compensacionCompleta
           ?"No se pudo completar el reintegro; se revirtieron los movimientos completados"
           :"No se pudo completar el reintegro y la compensación quedó incompleta; se requiere conciliación manual";
   throw new IllegalStateException(message,failure);
  }
 }

 private Prepared prepararReintegro(DetalleVenta d){
  return new Prepared(null,new ProductoDto.PresentacionDto(d.getPresentacionId(),d.getTipoPresentacion(),
          d.getVolumenMl(),d.getPrecioUnitario(),"ACTIVO"),d.getCantidad(),d.getSubtotal(),
          d.getProductoId(),d.getNombreProducto());
 }

 private ProductoDto.PresentacionDto elegirPresentacion(ProductoDto p,Long id){
  if(p.presentaciones()==null||p.presentaciones().size()!=3) throw new IllegalArgumentException("Producto sin sus tres presentaciones configuradas");
  if(id==null) return p.presentaciones().stream().filter(x->"BOTELLA".equals(x.tipo())).findFirst().orElse(p.presentaciones().get(0));
  return p.presentaciones().stream().filter(x->Objects.equals(x.id(),id)&&"ACTIVO".equals(x.estado())).findFirst().orElseThrow(()->new IllegalArgumentException("Presentación no disponible"));
 }

 private void validarStockAgregado(List<Prepared> prepared,Map<Long,InventarioDto> inventoryByProduct){
  Map<Long,List<Prepared>> byProduct=new LinkedHashMap<>();
  for(Prepared item:prepared)byProduct.computeIfAbsent(item.productoId(),key->new ArrayList<>()).add(item);
  for(Map.Entry<Long,List<Prepared>> entry:byProduct.entrySet()){
   List<Prepared> items=entry.getValue();
   InventarioDto inv=inventoryByProduct.get(entry.getKey());
   String name=items.get(0).nombreProducto();
   if(inv==null)throw new IllegalArgumentException("Inventario no configurado para "+name);
   int closedBottles=inv.stockActual()==null?0:inv.stockActual();
   int bottlesToSell=items.stream().filter(x->"BOTELLA".equals(x.presentacion.tipo())).mapToInt(Prepared::qty).sum();
   if(closedBottles<bottlesToSell)throw new IllegalArgumentException("Stock insuficiente para "+name+
           ": hay "+closedBottles+" botella(s) disponible(s) y se solicitaron "+bottlesToSell+".");
   long decants10ToSell=items.stream().filter(x->"DECANT_10ML".equals(x.presentacion.tipo())).mapToLong(Prepared::qty).sum();
   long decants5ToSell=items.stream().filter(x->"DECANT_5ML".equals(x.presentacion.tipo())).mapToLong(Prepared::qty).sum();
   long prepared10=inv.stockDecant10()==null?0:inv.stockDecant10();
   long prepared5=inv.stockDecant5()==null?0:inv.stockDecant5();
   long missing10=Math.max(0,decants10ToSell-prepared10);
   long missing5=Math.max(0,decants5ToSell-prepared5);
   BigDecimal decantsToSell=BigDecimal.valueOf(missing10).multiply(BigDecimal.TEN)
           .add(BigDecimal.valueOf(missing5).multiply(BigDecimal.valueOf(5)));
   if(decantsToSell.signum()==0)continue;
   BigDecimal bottleCapacity=items.get(0).producto.presentaciones().stream()
           .filter(x->"BOTELLA".equals(x.tipo())).map(ProductoDto.PresentacionDto::volumenMl)
           .filter(Objects::nonNull).findFirst().orElse(BigDecimal.ZERO).setScale(0,RoundingMode.FLOOR);
   int bottlesAvailableForDecants=closedBottles-bottlesToSell;
   BigDecimal decantCapacity=BigDecimal.valueOf(inv.volumenDecantMl()==null?0:inv.volumenDecantMl())
           .add(bottleCapacity.multiply(BigDecimal.valueOf(bottlesAvailableForDecants)));
   if(decantsToSell.compareTo(decantCapacity)>0){
    List<String> availability=new ArrayList<>();
    if(decants10ToSell>0){
     BigDecimal capacity10=decantCapacity.subtract(BigDecimal.valueOf(missing5).multiply(BigDecimal.valueOf(5))).max(BigDecimal.ZERO);
     long available10=prepared10+capacity10.divideToIntegralValue(BigDecimal.TEN).longValue();
     availability.add("decant 10 ml: "+available10+" disponible(s), solicitado(s) "+decants10ToSell);
    }
    if(decants5ToSell>0){
     BigDecimal capacity5=decantCapacity.subtract(BigDecimal.valueOf(missing10).multiply(BigDecimal.TEN)).max(BigDecimal.ZERO);
     long available5=prepared5+capacity5.divideToIntegralValue(BigDecimal.valueOf(5)).longValue();
     availability.add("decant 5 ml: "+available5+" disponible(s), solicitado(s) "+decants5ToSell);
    }
    throw new IllegalArgumentException("Stock insuficiente para "+name+": "+String.join("; ",availability)+
            ". La capacidad de decants es compartida entre presentaciones.");
   }
  }
 }

 private void descontar(Venta v,Prepared x){
  descontar(v,x,false);
 }

 private void descontar(Venta v,Prepared x,boolean ajusteCompensatorio){
  Map<String,Object> body=new LinkedHashMap<>();body.put("motivo",(ajusteCompensatorio?"Compensación de cancelación ":"Venta ")+v.getNumeroVenta());body.put("usuarioId",v.getUsuarioId());body.put("referenciaVentaId",v.getId());body.put("presentacionId",x.presentacion.id());
  if(x.presentacion.tipo().startsWith("DECANT_")){
   String path;
   if(ajusteCompensatorio){
    body.put("cantidad",x.qty);
    body.put("tipoPresentacion",x.presentacion.tipo());
    path="/decant/stock/ajuste/negativo";
   }else{
    int ml=x.presentacion.volumenMl().multiply(BigDecimal.valueOf(x.qty)).setScale(0,RoundingMode.CEILING).intValueExact();
    body.put("mililitros",ml);
    body.put("cantidadDecants",x.qty);
    body.put("tipoPresentacion",x.presentacion.tipo());
    int bottleMl=x.producto.presentaciones().stream().filter(p->"BOTELLA".equals(p.tipo()))
            .map(ProductoDto.PresentacionDto::volumenMl).filter(Objects::nonNull).findFirst()
            .orElseThrow(()->new IllegalArgumentException("El producto no tiene volumen de botella configurado"))
            .setScale(0,RoundingMode.FLOOR).intValueExact();
    body.put("botellaMl",bottleMl);
    path="/decant/venta";
   }
   client.post().uri(inventoryUrl+"/api/inventario/"+x.productoId()+path).body(body).retrieve().toBodilessEntity();
  }else{body.put("cantidad",x.qty);String path=ajusteCompensatorio?"/ajuste/negativo":"/salida";client.post().uri(inventoryUrl+"/api/inventario/"+x.productoId()+path).body(body).retrieve().toBodilessEntity();}
 }

 private void reintegrar(Venta v,Prepared x){
  Map<String,Object> body=new LinkedHashMap<>();body.put("motivo","Reintegro "+v.getNumeroVenta());body.put("usuarioId",v.getUsuarioId());body.put("referenciaVentaId",v.getId());body.put("presentacionId",x.presentacion.id());
  if(x.presentacion.tipo().startsWith("DECANT_")){body.put("cantidad",x.qty);body.put("tipoPresentacion",x.presentacion.tipo());client.post().uri(inventoryUrl+"/api/inventario/"+x.productoId()+"/decant/stock/ajuste/positivo").body(body).retrieve().toBodilessEntity();}
  else{body.put("cantidad",x.qty);client.post().uri(inventoryUrl+"/api/inventario/"+x.productoId()+"/ajuste/positivo").body(body).retrieve().toBodilessEntity();}
 }

 private void publicarVenta(Venta v,List<Prepared> prepared){
  List<SaleCreatedEvent.Item> items=prepared.stream().map(x->new SaleCreatedEvent.Item(x.productoId(),x.presentacion.id(),x.nombreProducto(),x.presentacion.tipo(),x.presentacion.volumenMl(),x.qty,x.line)).toList();
  SaleCreatedEvent event=new SaleCreatedEvent(v.getId(),v.getNumeroVenta(),LocalDate.now(),v.getTotal(),items);
  try{rabbit.convertAndSend(RabbitConfig.EXCHANGE,"sale.created",json.writeValueAsString(event));}catch(Exception e){log.warn("Venta creada, pero no se pudo publicar sale.created: {}",e.getMessage());}
 }
 private void publicarSimple(String key,Object event){try{rabbit.convertAndSend(RabbitConfig.EXCHANGE,key,json.writeValueAsString(event));}catch(Exception e){log.warn("No se pudo publicar {}: {}",key,e.getMessage());}}
 private String mensaje(Exception e){return e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}

 private record Prepared(ProductoDto producto,ProductoDto.PresentacionDto presentacion,int qty,BigDecimal line,Long forcedProductoId,String forcedNombre){
  Prepared(ProductoDto p,ProductoDto.PresentacionDto pr,int qty,BigDecimal line){this(p,pr,qty,line,null,null);}
  Long productoId(){return forcedProductoId!=null?forcedProductoId:producto.id();}
  String nombreProducto(){return forcedNombre!=null?forcedNombre:producto.nombre();}
 }
}

