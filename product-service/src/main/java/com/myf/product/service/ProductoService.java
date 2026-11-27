package com.myf.product.service;

import com.myf.product.dto.*;
import com.myf.product.entity.*;
import com.myf.product.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.*;

@Service
public class ProductoService {
    private static final Map<String, BigDecimal> FIXED_VOLUMES = Map.of("DECANT_10ML", BigDecimal.TEN, "DECANT_5ML", BigDecimal.valueOf(5));
    private static final Set<String> REQUIRED_TYPES = Set.of("BOTELLA", "DECANT_10ML", "DECANT_5ML");
    private final ProductoRepository repo; private final CategoriaRepository cats; private final MarcaRepository marcas;
    public ProductoService(ProductoRepository repo, CategoriaRepository cats, MarcaRepository marcas){this.repo=repo;this.cats=cats;this.marcas=marcas;}
    @Transactional(readOnly=true) public List<ProductoResponse> listarAdministracion(){return repo.findAllByOrderByNombreAsc().stream().map(this::toResponse).toList();}
    @Transactional(readOnly=true) public List<ProductoCatalogoResponse> listarCatalogo(){return repo.findDistinctByEstadoOrderByNombreAsc("ACTIVO").stream().map(this::toCatalogoResponse).toList();}
    @Transactional(readOnly=true) public ProductoResponse obtener(Long id){return toResponse(entidad(id));}
    @Transactional(readOnly=true) public ProductoCatalogoResponse obtenerCatalogo(Long id){Producto p=entidad(id);if(!"ACTIVO".equals(p.getEstado()))throw new IllegalArgumentException("Producto no encontrado");return toCatalogoResponse(p);}
    @Transactional public ProductoResponse crear(ProductoRequest r){if(repo.existsByCodigoIgnoreCase(r.codigo()))throw new IllegalArgumentException("El código ya existe");Producto p=new Producto();aplicarBase(p,r);aplicarPresentaciones(p,r);return toResponse(repo.save(p));}
    @Transactional public ProductoResponse actualizar(Long id,ProductoRequest r){Producto p=entidad(id);if(!p.getCodigo().equalsIgnoreCase(r.codigo())&&repo.existsByCodigoIgnoreCase(r.codigo()))throw new IllegalArgumentException("El código ya existe");aplicarBase(p,r);p.clearPresentaciones();repo.saveAndFlush(p);aplicarPresentaciones(p,r);return toResponse(repo.save(p));}
    @Transactional public ProductoResponse cambiarEstado(Long id,String estado){String s=estado==null?"":estado.trim().toUpperCase(Locale.ROOT);if(!Set.of("ACTIVO","INACTIVO").contains(s))throw new IllegalArgumentException("El estado debe ser ACTIVO o INACTIVO");Producto p=entidad(id);p.setEstado(s);return toResponse(repo.save(p));}
    private Producto entidad(Long id){return repo.findById(id).orElseThrow(()->new IllegalArgumentException("Producto no encontrado"));}
    private void aplicarBase(Producto p,ProductoRequest r){p.setCategoria(r.categoriaId()==null?null:cats.findById(r.categoriaId()).orElseThrow(()->new IllegalArgumentException("Categoría no encontrada")));p.setMarca(r.marcaId()==null?null:marcas.findById(r.marcaId()).orElseThrow(()->new IllegalArgumentException("Marca no encontrada")));p.setCodigo(r.codigo().trim());p.setNombre(r.nombre().trim());p.setDescripcion(r.descripcion());p.setNotasSalida(r.notasSalida());p.setNotasCorazon(r.notasCorazon());p.setNotasFondo(r.notasFondo());p.setGenero(r.genero());p.setImagenUrl(r.imagenUrl());}
    private void aplicarPresentaciones(Producto p,ProductoRequest r){Map<String,PresentacionRequest> byType=new HashMap<>();for(PresentacionRequest pr:r.presentaciones()){String type=pr.tipo().toUpperCase(Locale.ROOT);if(!REQUIRED_TYPES.contains(type)||byType.put(type,pr)!=null)throw new IllegalArgumentException("Cada producto debe tener una presentación única de cada tipo");if(!"BOTELLA".equals(type)&&pr.volumenMl().compareTo(FIXED_VOLUMES.get(type))!=0)throw new IllegalArgumentException("El volumen de los decants es fijo: 10 ml y 5 ml");}if(!byType.keySet().equals(REQUIRED_TYPES))throw new IllegalArgumentException("Se requieren exactamente BOTELLA, DECANT_10ML y DECANT_5ML");for(String type:List.of("BOTELLA","DECANT_10ML","DECANT_5ML")){PresentacionRequest request=byType.get(type);PresentacionProducto x=new PresentacionProducto();x.setTipo(type);x.setVolumenMl("BOTELLA".equals(type)?request.volumenMl():FIXED_VOLUMES.get(type));x.setPrecio(request.precio());p.addPresentacion(x);}}
    private ProductoResponse toResponse(Producto p){List<ProductoResponse.PresentacionResponse> prs=p.getPresentaciones().stream().sorted(Comparator.comparing(PresentacionProducto::getTipo)).map(x->new ProductoResponse.PresentacionResponse(x.getId(),x.getTipo(),x.getVolumenMl(),x.getPrecio(),p.getEstado())).toList();return new ProductoResponse(p.getId(),p.getCategoria()==null?null:p.getCategoria().getId(),p.getCategoria()==null?null:p.getCategoria().getNombre(),p.getMarca()==null?null:p.getMarca().getId(),p.getMarca()==null?null:p.getMarca().getNombre(),p.getCodigo(),p.getNombre(),p.getDescripcion(),p.getNotasSalida(),p.getNotasCorazon(),p.getNotasFondo(),p.getGenero(),p.getImagenUrl(),p.getEstado(),prs);}
    private ProductoCatalogoResponse toCatalogoResponse(Producto p){List<ProductoCatalogoResponse.Presentacion> prs=p.getPresentaciones().stream().sorted(Comparator.comparing(PresentacionProducto::getTipo)).map(x->new ProductoCatalogoResponse.Presentacion(x.getId(),x.getTipo(),x.getVolumenMl(),x.getPrecio())).toList();return new ProductoCatalogoResponse(p.getId(),p.getCodigo(),p.getCategoria()==null?null:p.getCategoria().getNombre(),p.getMarca()==null?null:p.getMarca().getNombre(),p.getNombre(),p.getGenero(),p.getDescripcion(),p.getNotasSalida(),p.getNotasCorazon(),p.getNotasFondo(),p.getImagenUrl(),prs);}
}
