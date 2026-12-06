package com.creconf.frontend.views.comunes;

import com.creconf.backend.dto.ClienteResponse;
import com.creconf.backend.dto.EmpleadoResponse;
import com.creconf.backend.dto.InsumoResponse;
import com.creconf.backend.dto.ProductoResponse;
import com.creconf.backend.entity.Proveedor;
import com.creconf.backend.service.ClienteService;
import com.creconf.backend.service.EmpleadoService;
import com.creconf.backend.service.InsumoService;
import com.creconf.backend.service.ProductoService;
import com.creconf.backend.service.ProveedorService;
import com.creconf.frontend.views.Formatos;
import com.vaadin.flow.component.combobox.ComboBox;
import org.springframework.data.domain.PageRequest;

import java.util.List;

/** Listas desplegables que se repiten en varias pantallas. Solo llaman servicios. */
public final class Selectores {

    /** Areas de la empresa (empleado.area_responsable). */
    public static final String VENTAS = "Ventas";
    public static final String DISENO = "Diseño";
    public static final String PRODUCCION = "Producción";
    public static final String ALMACEN = "Almacén";

    public static final List<String> CIUDADES = List.of("Santa Cruz de la Sierra", "La Paz", "El Alto", "Cochabamba",
            "Sucre", "Oruro", "Potosí", "Tarija", "Trinidad", "Cobija", "Montero", "Warnes");

    public static final List<String> LINEAS = List.of("Estándar", "Premium", "Élite");

    /** Categorias de insumo del documento del proyecto (se puede escribir otra). */
    public static final List<String> CATEGORIAS_INSUMO = List.of("Tela", "Insumo", "Materia prima", "Oficina",
            "Limpieza", "Botiquín");

    public static final List<String> UNIDADES = List.of("Metros", "Conos", "Litros", "Unidades", "Hojas", "Kilos", "Rollos");

    private Selectores() {
    }

    /** Clientes habilitados, buscando por nombre, documento o ciudad mientras se escribe. */
    public static ComboBox<ClienteResponse> cliente(ClienteService clientes, String etiqueta) {
        ComboBox<ClienteResponse> c = new ComboBox<>(etiqueta);
        c.setItemLabelGenerator(x -> x.nombre() + " · " + x.nroDocumento());
        c.setItems(consulta -> clientes.buscar(consulta.getFilter().orElse(""), false,
                PageRequest.of(consulta.getPage(), consulta.getPageSize())).stream());
        c.setPlaceholder("Escribe el nombre o documento…");
        c.setClearButtonVisible(true);
        return c;
    }

    /** Empleados habilitados de un area (Ventas, Diseño, Producción, Almacén). */
    public static ComboBox<EmpleadoResponse> empleado(EmpleadoService empleados, String area, String etiqueta) {
        ComboBox<EmpleadoResponse> c = new ComboBox<>(etiqueta);
        c.setItems(empleados.listarPorArea(area));
        c.setItemLabelGenerator(EmpleadoResponse::nombre);
        return c;
    }

    /** Productos habilitados del catalogo. */
    public static ComboBox<ProductoResponse> producto(ProductoService productos, String etiqueta) {
        ComboBox<ProductoResponse> c = new ComboBox<>(etiqueta);
        c.setItems(productos.listar(PageRequest.of(0, 500)).getContent());
        c.setItemLabelGenerator(p -> p.nombreConCodigo() + ("STRIVO".equals(p.marca()) ? " · STRIVO" : "") + " · " + Formatos.bs(p.precioBase()));
        return c;
    }

    /** Insumos del inventario (todos). */
    public static ComboBox<InsumoResponse> insumo(InsumoService insumos, String etiqueta) {
        ComboBox<InsumoResponse> c = new ComboBox<>(etiqueta);
        c.setItems(insumos.listar(PageRequest.of(0, 1000)).getContent());
        c.setItemLabelGenerator(i -> i.codigoSku() + " · " + i.nombre() + " (" + i.unidadMedida() + ")");
        return c;
    }

    /** Proveedores habilitados. */
    public static ComboBox<Proveedor> proveedor(ProveedorService proveedores, String etiqueta) {
        ComboBox<Proveedor> c = new ComboBox<>(etiqueta);
        c.setItems(proveedores.listar(PageRequest.of(0, 500)).getContent());
        c.setItemLabelGenerator(Proveedor::getNombre);
        return c;
    }

    /** Lista con opciones sugeridas que tambien acepta un valor escrito a mano. */
    public static ComboBox<String> abierta(String etiqueta, List<String> opciones) {
        ComboBox<String> c = new ComboBox<>(etiqueta, opciones);
        c.setAllowCustomValue(true);
        c.addCustomValueSetListener(e -> c.setValue(e.getDetail()));
        return c;
    }

    /** Ciudad de la lista o escrita a mano. */
    public static ComboBox<String> ciudad(String etiqueta) {
        ComboBox<String> c = new ComboBox<>(etiqueta, CIUDADES);
        c.setAllowCustomValue(true);
        c.addCustomValueSetListener(e -> c.setValue(e.getDetail()));
        return c;
    }
}
