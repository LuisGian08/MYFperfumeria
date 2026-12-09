package com.myf.product.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "Producto", schema = "dbo")
public class Producto {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "Id") private Long id;
    @ManyToOne @JoinColumn(name = "CategoriaId") private Categoria categoria;
    @ManyToOne @JoinColumn(name = "MarcaId") private Marca marca;
    @Column(name = "Codigo", nullable = false, unique = true, length = 80) private String codigo;
    @Column(name = "Nombre", nullable = false, length = 160) private String nombre;
    @Column(name = "Descripcion", length = 1200) private String descripcion;
    @Column(name = "NotasSalida", length = 1000) private String notasSalida;
    @Column(name = "NotasCorazon", length = 1000) private String notasCorazon;
    @Column(name = "NotasFondo", length = 1000) private String notasFondo;
    @Column(name = "Genero", nullable = false, length = 20) private String genero = "UNISEX";
    @Column(name = "ImagenUrl", length = 1000) private String imagenUrl;
    @Column(name = "CostoBotella", precision = 12, scale = 2) private BigDecimal costoBotella;
    @Column(name = "Estado", nullable = false, length = 20) private String estado = "ACTIVO";
    @OneToMany(mappedBy = "producto", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<PresentacionProducto> presentaciones = new ArrayList<>();

    public void addPresentacion(PresentacionProducto x) { x.setProducto(this); presentaciones.add(x); }
    public void clearPresentaciones() { presentaciones.clear(); }
    public Long getId(){return id;} public void setId(Long v){id=v;}
    public Categoria getCategoria(){return categoria;} public void setCategoria(Categoria v){categoria=v;}
    public Marca getMarca(){return marca;} public void setMarca(Marca v){marca=v;}
    public String getCodigo(){return codigo;} public void setCodigo(String v){codigo=v;}
    public String getNombre(){return nombre;} public void setNombre(String v){nombre=v;}
    public String getDescripcion(){return descripcion;} public void setDescripcion(String v){descripcion=v;}
    public String getNotasSalida(){return notasSalida;} public void setNotasSalida(String v){notasSalida=v;}
    public String getNotasCorazon(){return notasCorazon;} public void setNotasCorazon(String v){notasCorazon=v;}
    public String getNotasFondo(){return notasFondo;} public void setNotasFondo(String v){notasFondo=v;}
    public String getGenero(){return genero;} public void setGenero(String v){genero=v;}
    public String getImagenUrl(){return imagenUrl;} public void setImagenUrl(String v){imagenUrl=v;}
    public BigDecimal getCostoBotella(){return costoBotella;} public void setCostoBotella(BigDecimal v){costoBotella=v;}
    public String getEstado(){return estado;} public void setEstado(String v){estado=v;}
    public List<PresentacionProducto> getPresentaciones(){return presentaciones;}
}
