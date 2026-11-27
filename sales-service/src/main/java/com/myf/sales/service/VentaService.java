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
  List<Prepared> prepared=new ArrayList<>(); BigDecimal subtotal=BigDecimal.ZERO;

  for(VentaRequest.Item item:r.items()){
   ProductoDto p=client.get().uri(productUrl+"/internal/api/productos/"+item.productoId()).retrieve().body(ProductoDto.class);
   if(p==null||!"ACTIVO".equals(p.estado())) throw new IllegalArgumentException("Producto invÃ¡lido: "+item.productoId());
   ProductoDto.PresentacionDto pr=elegirPresentacion(p,item.presentacionId());
   InventarioDto inv=client.get().uri(inventoryUrl+"/api/inventario/"+item.productoId()).retrieve().body(InventarioDto.class);
   validarStock(p,pr,item.cantidad(),inv);
   BigDecimal line=pr.precio().multiply(BigDecimal.valueOf(item.cantidad()));
   subtotal=subtotal.add(line); prepared.add(new Prepared(p,pr,item.cantidad(),line));
  }

  // El checkout no puede autoconcederse descuentos; los descuentos de ventas administrativas se validan.
  BigDecimal descuento=checkout?BigDecimal.ZERO:(r.descuento()==null?BigDecimal.ZERO:r.descuento());
  if(descuento.compareTo(BigDecimal.ZERO)<0||descuento.compareTo(subtotal)>0) throw new IllegalArgumentException("Descuento invÃ¡lido");

  Venta v=new Venta();
  v.setUsuarioId(usuarioId);
  if(!checkout){
   VentaRequest.Cliente cliente=r.cliente();
   v.setClienteNombre(cliente.nombre().trim());
   v.setClienteApellido(cliente.apellido().trim());
   v.setClienteDni(cliente.dni().trim());
   v.setClienteCorreo(cliente.correo().trim().toLowerCase(Locale.ROOT));
   v.setClienteDireccion(cliente.direccion()==null||cliente.direccion().isBlank()?null:cliente.direccion().trim());
  }
  v.setMetodoPago(r.metodoPago().toUpperCase()); v.setObservacion(r.observacion());
  String tipoEntrega = r.tipoEntrega()==null?"RECOJO":r.tipoEntrega().toUpperCase(Locale.ROOT);
  String direccionEntrega = r.direccionEntrega()==null?null:r.direccionEntrega().trim();
  if("DELIVERY".equals(tipoEntrega) && checkout && (direccionEntrega==null || direccionEntrega.isBlank())) {
   throw new IllegalArgumentException("La dirección de entrega es obligatoria para delivery");
  }
  v.setTipoEntrega(tipoEntrega);
  v.setDireccionEntrega("DELIVERY".equals(tipoEntrega) && direccionEntrega!=null && !direccionEntrega.isBlank() ? direccionEntrega : null);
  v.setCanal(checkout?"WEB":(r.canal()==null?"ADMIN":r.canal().toUpperCase()));
  v.setEstado(checkout?"PENDIENTE":"REGISTRADA");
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
   for(Prepared x:prepared){descontar(v,x);descontados.add(x);}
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
  Venta v=obtener(id); String nuevo=estado.toUpperCase();
  Set<String> permitidos=Set.of("PENDIENTE","CONFIRMADO","PREPARANDO","LISTO","ENTREGADO","CANCELADO","REGISTRADA");
  if(!permitidos.contains(nuevo)) throw new IllegalArgumentException("Estado de pedido invÃ¡lido");
  if("CANCELADO".equals(v.getEstado()) && !"CANCELADO".equals(nuevo)) throw new IllegalArgumentException("Un pedido cancelado no puede reactivarse automÃ¡ticamente");
  if("ENTREGADO".equals(v.getEstado()) && "CANCELADO".equals(nuevo)) throw new IllegalArgumentException("Un pedido entregado no puede cancelarse desde este flujo");
  if("CANCELADO".equals(nuevo)&&!"CANCELADO".equals(v.getEstado())&&!Boolean.TRUE.equals(v.getStockReintegrado())){
   reintegrarConCompensacion(v);
   v.setStockReintegrado(true); publicarSimple("order.cancelled",Map.of("ventaId",v.getId(),"numeroVenta",v.getNumeroVenta()));
  }
  v.setEstado(nuevo); return repo.save(v);
 }

 @Transactional
 public Venta cambiarEstadoPago(Long id, String estadoPago){
  if(estadoPago==null||estadoPago.isBlank()) throw new IllegalArgumentException("Estado de pago invÃ¡lido");
  Venta venta=obtener(id);
  String nuevo=estadoPago.toUpperCase(Locale.ROOT);
  if(!Set.of("PENDIENTE","PAGADO").contains(nuevo)) throw new IllegalArgumentException("Estado de pago invÃ¡lido");
  if("CANCELADO".equals(venta.getEstado())) throw new IllegalArgumentException("No se puede modificar el pago de un pedido cancelado");
  venta.setEstadoPago(nuevo);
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
           :"No se pudo completar el reintegro y la compensaciÃ³n quedÃ³ incompleta; se requiere conciliaciÃ³n manual";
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
  return p.presentaciones().stream().filter(x->Objects.equals(x.id(),id)&&"ACTIVO".equals(x.estado())).findFirst().orElseThrow(()->new IllegalArgumentException("PresentaciÃ³n no disponible"));
 }

 private void validarStock(ProductoDto p,ProductoDto.PresentacionDto pr,int qty,InventarioDto inv){
  if(inv==null) throw new IllegalArgumentException("Inventario no configurado para "+p.nombre());
  if(pr.tipo().startsWith("DECANT_")){
   int ml=pr.volumenMl().multiply(BigDecimal.valueOf(qty)).setScale(0,RoundingMode.CEILING).intValueExact();
   if(inv.volumenDecantMl()==null||inv.volumenDecantMl()<ml) throw new IllegalArgumentException("Volumen insuficiente para "+p.nombre()+" ("+pr.volumenMl()+" ml)");
  }else if(inv.stockActual()==null||inv.stockActual()<qty) throw new IllegalArgumentException("Stock insuficiente para "+p.nombre());
 }

 private void descontar(Venta v,Prepared x){
  descontar(v,x,false);
 }

 private void descontar(Venta v,Prepared x,boolean ajusteCompensatorio){
  Map<String,Object> body=new LinkedHashMap<>();body.put("motivo",(ajusteCompensatorio?"CompensaciÃ³n de cancelaciÃ³n ":"Venta ")+v.getNumeroVenta());body.put("usuarioId",v.getUsuarioId());body.put("referenciaVentaId",v.getId());body.put("presentacionId",x.presentacion.id());
  if(x.presentacion.tipo().startsWith("DECANT_")){
   int ml=x.presentacion.volumenMl().multiply(BigDecimal.valueOf(x.qty)).setScale(0,RoundingMode.CEILING).intValueExact();body.put("mililitros",ml);
   String path=ajusteCompensatorio?"/decant/ajuste/negativo":"/decant/salida";
   client.post().uri(inventoryUrl+"/api/inventario/"+x.productoId()+path).body(body).retrieve().toBodilessEntity();
  }else{body.put("cantidad",x.qty);String path=ajusteCompensatorio?"/ajuste/negativo":"/salida";client.post().uri(inventoryUrl+"/api/inventario/"+x.productoId()+path).body(body).retrieve().toBodilessEntity();}
 }

 private void reintegrar(Venta v,Prepared x){
  Map<String,Object> body=new LinkedHashMap<>();body.put("motivo","Reintegro "+v.getNumeroVenta());body.put("usuarioId",v.getUsuarioId());body.put("referenciaVentaId",v.getId());body.put("presentacionId",x.presentacion.id());
  if(x.presentacion.tipo().startsWith("DECANT_")){int ml=x.presentacion.volumenMl().multiply(BigDecimal.valueOf(x.qty)).setScale(0,RoundingMode.CEILING).intValueExact();body.put("mililitros",ml);client.post().uri(inventoryUrl+"/api/inventario/"+x.productoId()+"/decant/ajuste/positivo").body(body).retrieve().toBodilessEntity();}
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

