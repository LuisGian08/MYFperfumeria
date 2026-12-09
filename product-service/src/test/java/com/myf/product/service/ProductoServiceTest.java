package com.myf.product.service;

import com.myf.product.dto.*;
import com.myf.product.entity.Producto;
import com.myf.product.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.math.BigDecimal;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductoServiceTest {
    @Mock ProductoRepository products;
    @Mock CategoriaRepository categories;
    @Mock MarcaRepository brands;
    ProductoService service;
    @BeforeEach void setup(){service=new ProductoService(products,categories,brands);}

    @Test void crearExigeYGuardaLasTresPresentaciones(){
        ProductoRequest request=new ProductoRequest(null,null,"MYF-01","Perfume","Descripción",null,null,null,"UNISEX",null,
                new BigDecimal("45.00"), List.of(
                new PresentacionRequest("BOTELLA",new BigDecimal("100"),new BigDecimal("250")),
                new PresentacionRequest("DECANT_10ML",BigDecimal.TEN,new BigDecimal("35")),
                new PresentacionRequest("DECANT_5ML",BigDecimal.valueOf(5),new BigDecimal("20"))));
        when(products.existsByCodigoIgnoreCase(request.codigo())).thenReturn(false);
        when(products.save(any(Producto.class))).thenAnswer(invocation->{Producto p=invocation.getArgument(0);p.setId(4L);return p;});
        ProductoResponse created=service.crear(request);
        assertThat(created.costoBotella()).isEqualByComparingTo("45.00");
        assertThat(created.presentaciones()).hasSize(3);
        assertThat(created.presentaciones()).extracting(ProductoResponse.PresentacionResponse::tipo)
                .containsExactlyInAnyOrder("BOTELLA","DECANT_10ML","DECANT_5ML");
    }

    @Test void rechazaVolumenDeDecantNoFijo(){
        ProductoRequest request=new ProductoRequest(null,null,"MYF-02","Perfume",null,null,null,null,"UNISEX",null,
                new BigDecimal("12.00"), List.of(
                new PresentacionRequest("BOTELLA",BigDecimal.valueOf(100),BigDecimal.TEN),
                new PresentacionRequest("DECANT_10ML",BigDecimal.valueOf(9),BigDecimal.TEN),
                new PresentacionRequest("DECANT_5ML",BigDecimal.valueOf(5),BigDecimal.TEN)));
        when(products.existsByCodigoIgnoreCase(request.codigo())).thenReturn(false);
        assertThatThrownBy(()->service.crear(request)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("fijo");
    }

    @Test
    void costoBotellaSePuedeCompletarUnaSolaVezEnProductoExistente(){
        Producto producto = new Producto();
        producto.setId(8L);
        producto.setCodigo("MYF-08");
        when(products.findById(8L)).thenReturn(java.util.Optional.of(producto));
        when(products.saveAndFlush(any(Producto.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(products.save(any(Producto.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.actualizar(8L, requestConCosto("MYF-08", "32.50"));

        assertThat(producto.getCostoBotella()).isEqualByComparingTo("32.50");
    }

    @Test
    void costoBotellaNoSePuedeModificarLuegoDeRegistrado(){
        Producto producto = new Producto();
        producto.setId(9L);
        producto.setCodigo("MYF-09");
        producto.setCostoBotella(new BigDecimal("32.50"));
        when(products.findById(9L)).thenReturn(java.util.Optional.of(producto));

        assertThatThrownBy(() -> service.actualizar(9L, requestConCosto("MYF-09", "40.00")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no se puede modificar");
        verify(products, never()).save(any(Producto.class));
    }

    private ProductoRequest requestConCosto(String codigo, String costo) {
        return new ProductoRequest(null, null, codigo, "Perfume", null, null, null, null, "UNISEX", null,
                new BigDecimal(costo), List.of(
                new PresentacionRequest("BOTELLA", new BigDecimal("100"), new BigDecimal("250")),
                new PresentacionRequest("DECANT_10ML", BigDecimal.TEN, new BigDecimal("35")),
                new PresentacionRequest("DECANT_5ML", BigDecimal.valueOf(5), new BigDecimal("20"))));
    }
}
