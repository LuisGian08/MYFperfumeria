package com.myf.product.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name="PresentacionProducto", schema="dbo", uniqueConstraints=@UniqueConstraint(name="UQ_Presentacion_Producto_Tipo", columnNames={"ProductoId","Tipo"}))
public class PresentacionProducto {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) @Column(name="Id") private Long id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="ProductoId", nullable=false) private Producto producto;
    @Column(name="Tipo", nullable=false, length=20) private String tipo;
    @Column(name="VolumenMl", nullable=false, precision=10, scale=2) private BigDecimal volumenMl;
    @Column(name="Precio", nullable=false, precision=12, scale=2) private BigDecimal precio;
    public Long getId(){return id;}
    public Producto getProducto(){return producto;} public void setProducto(Producto v){producto=v;}
    public String getTipo(){return tipo;} public void setTipo(String v){tipo=v;}
    public BigDecimal getVolumenMl(){return volumenMl;} public void setVolumenMl(BigDecimal v){volumenMl=v;}
    public BigDecimal getPrecio(){return precio;} public void setPrecio(BigDecimal v){precio=v;}
}
