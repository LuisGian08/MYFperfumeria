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
        ProductoRequest request=new ProductoRequest(null,null,"MYF-01","Perfume","Descripción",null,null,null,"UNISEX",null,List.of(
                new PresentacionRequest("BOTELLA",new BigDecimal("100"),new BigDecimal("250")),
                new PresentacionRequest("DECANT_10ML",BigDecimal.TEN,new BigDecimal("35")),
                new PresentacionRequest("DECANT_5ML",BigDecimal.valueOf(5),new BigDecimal("20"))));
        when(products.existsByCodigoIgnoreCase(request.codigo())).thenReturn(false);
        when(products.save(any(Producto.class))).thenAnswer(invocation->{Producto p=invocation.getArgument(0);p.setId(4L);return p;});
        ProductoResponse created=service.crear(request);
        assertThat(created.presentaciones()).hasSize(3);
        assertThat(created.presentaciones()).extracting(ProductoResponse.PresentacionResponse::tipo)
                .containsExactlyInAnyOrder("BOTELLA","DECANT_10ML","DECANT_5ML");
    }

    @Test void rechazaVolumenDeDecantNoFijo(){
        ProductoRequest request=new ProductoRequest(null,null,"MYF-02","Perfume",null,null,null,null,"UNISEX",null,List.of(
                new PresentacionRequest("BOTELLA",BigDecimal.valueOf(100),BigDecimal.TEN),
                new PresentacionRequest("DECANT_10ML",BigDecimal.valueOf(9),BigDecimal.TEN),
                new PresentacionRequest("DECANT_5ML",BigDecimal.valueOf(5),BigDecimal.TEN)));
        when(products.existsByCodigoIgnoreCase(request.codigo())).thenReturn(false);
        assertThatThrownBy(()->service.crear(request)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("fijo");
    }
}
