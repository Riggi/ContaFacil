package com.upiicsa.contafacil

import java.util.UUID

enum class AccountRole(val groupName: String) {
    ACTIVO_CIRCULANTE("Activo Circulante"),
    ACTIVO_NO_CIRCULANTE("Activo no Circulante"),
    ACTIVO_CONTRA("Cuentas Complementarias"),
    PASIVO_CORTO_PLAZO("Pasivo a Corto Plazo"),
    PASIVO_LARGO_PLAZO("Pasivo a Largo Plazo"),
    CAPITAL("Capital Contable"),
    RESULTADO_EJERCICIO("Capital Contable"),
    RETIROS("Capital Contable"),

    VENTAS("Ingresos"),
    DEVOLUCIONES_VENTAS("Ingresos"),
    DEVOLUCIONES_DESCUENTOS_VENTAS("Ingresos"),
    DESCUENTOS_VENTAS("Ingresos"),
    PRODUCTOS_FINANCIEROS("Ingresos"),
    OTROS_PRODUCTOS("Ingresos"),

    COSTO_VENTAS_DIRECTO("Costos y Gastos"),
    INVENTARIO_INICIAL("Costos y Gastos"),
    COMPRAS("Costos y Gastos"),
    GASTOS_COMPRA("Costos y Gastos"),
    DEVOLUCIONES_COMPRAS("Costos y Gastos"),
    DESCUENTOS_COMPRAS("Costos y Gastos"),
    INVENTARIO_FINAL("Costos y Gastos"),
    GASTOS_VENTA("Costos y Gastos"),
    GASTOS_ADMINISTRACION("Costos y Gastos"),
    GASTOS_GENERALES("Costos y Gastos"),
    DEPRECIACION_CONTABLE("Costos y Gastos"),
    GASTOS_FINANCIEROS("Costos y Gastos"),
    OTROS_GASTOS("Costos y Gastos"),
    COSTO_VENTA_ACTIVO_FIJO("Costos y Gastos"),
    IMPUESTOS_UTILIDAD("Costos y Gastos")
}

data class AccountTemplate(
    val name: String,
    val role: AccountRole,
    val code: String = "",
    val selectable: Boolean = true,
    val aliases: List<String> = emptyList()
) {
    // Solo se muestra el nombre; la numeración no aparece en la interfaz.
    val displayName: String
        get() = name
}

data class AccountEntry(
    val id: String = UUID.randomUUID().toString(),
    val accountName: String,
    val role: AccountRole,
    val amountCents: Long
)

object AccountCatalog {

    val templates = listOf(

        // ACTIVO CIRCULANTE
        AccountTemplate(
            "Caja",
            AccountRole.ACTIVO_CIRCULANTE,
            aliases = listOf("EFECTIVO")
        ),
        AccountTemplate("Bancos", AccountRole.ACTIVO_CIRCULANTE),
        AccountTemplate("Clientes", AccountRole.ACTIVO_CIRCULANTE),
        AccountTemplate("Deudores diversos", AccountRole.ACTIVO_CIRCULANTE),

        AccountTemplate(
            "Cuentas y documentos por cobrar",
            AccountRole.ACTIVO_CIRCULANTE,
            aliases = listOf(
                "DOCUMENTOS POR COBRAR",
                "CUENTAS POR COBRAR"
            )
        ),

        AccountTemplate(
            "Documentos por cobrar",
            AccountRole.ACTIVO_CIRCULANTE
        ),

        AccountTemplate(
            "Pagos anticipados",
            AccountRole.ACTIVO_CIRCULANTE
        ),

        AccountTemplate(
            "Rentas pagadas por anticipado",
            AccountRole.ACTIVO_CIRCULANTE,
            aliases = listOf("RENTAS PAGADAS POR ANT.")
        ),

        AccountTemplate(
            "Seguros pagados por anticipado",
            AccountRole.ACTIVO_CIRCULANTE,
            aliases = listOf("SEGUROS PAGADOS POR ANT.")
        ),

        AccountTemplate(
            "Impuestos a favor",
            AccountRole.ACTIVO_CIRCULANTE
        ),

        AccountTemplate(
            "IVA acreditable",
            AccountRole.ACTIVO_CIRCULANTE,
            aliases = listOf("IVA ACREDITABLE PAGADO")
        ),

        AccountTemplate(
            "IVA por acreditar",
            AccountRole.ACTIVO_CIRCULANTE,
            aliases = listOf("IVA ACREDITABLE NO PAGADO")
        ),

        AccountTemplate(
            "Inventario",
            AccountRole.ACTIVO_CIRCULANTE
        ),

        AccountTemplate(
            "Almacén",
            AccountRole.ACTIVO_CIRCULANTE,
            aliases = listOf("MERCANCÍAS", "MERCANCIAS")
        ),

        AccountTemplate(
            "Otros activos circulantes",
            AccountRole.ACTIVO_CIRCULANTE
        ),

        // ACTIVO NO CIRCULANTE
        AccountTemplate(
            "Terreno",
            AccountRole.ACTIVO_NO_CIRCULANTE,
            aliases = listOf("TERRENOS")
        ),

        AccountTemplate(
            "Edificio",
            AccountRole.ACTIVO_NO_CIRCULANTE,
            aliases = listOf("EDIFICIOS")
        ),

        AccountTemplate(
            "Maquinaria y equipo",
            AccountRole.ACTIVO_NO_CIRCULANTE
        ),

        AccountTemplate(
            "Automóviles",
            AccountRole.ACTIVO_NO_CIRCULANTE,
            aliases = listOf("AUTOMOVILES", "AUTOS")
        ),

        AccountTemplate(
            "Equipo de transporte",
            AccountRole.ACTIVO_NO_CIRCULANTE,
            aliases = listOf(
                "EQ. DE TRANSPORTE",
                "EQUIPO DE TRANSPORTE"
            )
        ),

        AccountTemplate(
            "Mobiliario y equipo de oficina",
            AccountRole.ACTIVO_NO_CIRCULANTE,
            aliases = listOf(
                "MOBILIARIO Y EQUIPO",
                "MOB. Y EQ.",
                "EQUIPO DE OFICINA"
            )
        ),

        AccountTemplate(
            "Equipo de cómputo",
            AccountRole.ACTIVO_NO_CIRCULANTE,
            aliases = listOf(
                "EQUIPO DE COMPUTO",
                "EQ. DE COMPUTO",
                "EQ. DE CÓMPUTO"
            )
        ),

        AccountTemplate(
            "Gastos de organización",
            AccountRole.ACTIVO_NO_CIRCULANTE,
            aliases = listOf(
                "GASTOS DE ORGANIZACION",
                "GASTOS PREOPERATIVOS"
            )
        ),

        AccountTemplate(
            "Gastos de instalación",
            AccountRole.ACTIVO_NO_CIRCULANTE
        ),

        AccountTemplate(
            "Amortización de activos diferidos",
            AccountRole.ACTIVO_NO_CIRCULANTE
        ),

        AccountTemplate(
            "Cuentas y documentos por cobrar a largo plazo",
            AccountRole.ACTIVO_NO_CIRCULANTE
        ),

        // CUENTAS COMPLEMENTARIAS
        AccountTemplate(
            "Depreciación acumulada de edificio",
            AccountRole.ACTIVO_CONTRA,
            aliases = listOf("DEPRECIACION EDIFICIO")
        ),

        AccountTemplate(
            "Depreciación acumulada de maquinaria y equipo",
            AccountRole.ACTIVO_CONTRA,
            aliases = listOf(
                "DEPRECIACION MAQUINARIA Y EQUIPO"
            )
        ),

        AccountTemplate(
            "Depreciación acumulada de equipo de transporte",
            AccountRole.ACTIVO_CONTRA,
            aliases = listOf(
                "DEPRECIACIÓN EQ. DE TRANSPORTE",
                "DEPRECIACION EQ. DE TRANSPORTE"
            )
        ),

        AccountTemplate(
            "Depreciación acumulada de mobiliario y equipo",
            AccountRole.ACTIVO_CONTRA,
            aliases = listOf(
                "DEPRECIACIÓN MOB. Y EQ.",
                "DEPRECIACION MOB. Y EQ."
            )
        ),

        AccountTemplate(
            "Depreciación acumulada de equipo de cómputo",
            AccountRole.ACTIVO_CONTRA,
            aliases = listOf(
                "DEPRECIACIÓN EQ. DE CÓMPUTO",
                "DEPRECIACION EQ. DE COMPUTO"
            )
        ),

        AccountTemplate(
            "Amortización acumulada",
            AccountRole.ACTIVO_CONTRA
        ),

        // PASIVO A CORTO PLAZO
        AccountTemplate(
            "Proveedores",
            AccountRole.PASIVO_CORTO_PLAZO
        ),

        AccountTemplate(
            "Cuentas y documentos por pagar a corto plazo",
            AccountRole.PASIVO_CORTO_PLAZO,
            aliases = listOf(
                "DOCUMENTOS POR PAGAR",
                "CUENTAS POR PAGAR"
            )
        ),

        AccountTemplate(
            "Documentos por pagar",
            AccountRole.PASIVO_CORTO_PLAZO
        ),

        AccountTemplate(
            "Cobros anticipados",
            AccountRole.PASIVO_CORTO_PLAZO
        ),

        AccountTemplate(
            "Rentas cobradas por anticipado",
            AccountRole.PASIVO_CORTO_PLAZO
        ),

        AccountTemplate(
            "Intereses cobrados por anticipado",
            AccountRole.PASIVO_CORTO_PLAZO
        ),

        AccountTemplate(
            "Acreedores diversos",
            AccountRole.PASIVO_CORTO_PLAZO
        ),

        AccountTemplate(
            "IVA trasladado",
            AccountRole.PASIVO_CORTO_PLAZO,
            aliases = listOf("IVA TRASLADADO COBRADO")
        ),

        AccountTemplate(
            "IVA trasladado no cobrado",
            AccountRole.PASIVO_CORTO_PLAZO,
            aliases = listOf("IVA POR TRASLADAR")
        ),

        AccountTemplate(
            "Cuotas por pagar",
            AccountRole.PASIVO_CORTO_PLAZO,
            aliases = listOf("CUOTAS E IMPUESTOS POR PAGAR")
        ),

        AccountTemplate(
            "Impuestos por pagar",
            AccountRole.PASIVO_CORTO_PLAZO
        ),

        AccountTemplate(
            "ISR por pagar",
            AccountRole.PASIVO_CORTO_PLAZO,
            aliases = listOf("IMPUESTO SOBRE LA RENTA POR PAGAR")
        ),

        AccountTemplate(
            "PTU por pagar",
            AccountRole.PASIVO_CORTO_PLAZO,
            aliases = listOf(
                "PARTICIPACIÓN DE UTILIDADES POR PAGAR",
                "PARTICIPACION DE UTILIDADES POR PAGAR"
            )
        ),

        AccountTemplate(
            "Sueldos y salarios por pagar",
            AccountRole.PASIVO_CORTO_PLAZO
        ),

        AccountTemplate(
            "Dividendos por pagar",
            AccountRole.PASIVO_CORTO_PLAZO
        ),

        // PASIVO A LARGO PLAZO
        AccountTemplate(
            "Acreedores diversos a largo plazo",
            AccountRole.PASIVO_LARGO_PLAZO
        ),

        AccountTemplate(
            "Cuentas por pagar a largo plazo",
            AccountRole.PASIVO_LARGO_PLAZO,
            aliases = listOf(
                "CUENTAS POR PAGAR LARG PLAZO",
                "CUENTAS Y DOCUMENTOS POR PAGAR A LARGO PLAZO"
            )
        ),

        AccountTemplate(
            "Documentos por pagar a largo plazo",
            AccountRole.PASIVO_LARGO_PLAZO
        ),

        AccountTemplate(
            "Hipotecas por pagar",
            AccountRole.PASIVO_LARGO_PLAZO,
            aliases = listOf("HIPOTECAS")
        ),

        AccountTemplate(
            "Préstamos bancarios a largo plazo",
            AccountRole.PASIVO_LARGO_PLAZO
        ),

        // CAPITAL CONTABLE
        AccountTemplate(
            "Capital social",
            AccountRole.CAPITAL
        ),

        AccountTemplate(
            "Reserva legal",
            AccountRole.CAPITAL
        ),

        AccountTemplate(
            "Utilidades acumuladas",
            AccountRole.CAPITAL,
            aliases = listOf(
                "UTILIDADES DE EJERCICIOS ANTERIORES",
                "RESULTADOS ACUMULADOS",
                "RESULTADO DE EJERCICIOS ANTERIORES"
            )
        ),

        AccountTemplate(
            "Utilidad del ejercicio (se calcula automáticamente)",
            AccountRole.RESULTADO_EJERCICIO,
            selectable = false,
            aliases = listOf(
                "UTILIDAD DEL EJERCICIO",
                "RESULTADO DEL EJERCICIO"
            )
        ),

        AccountTemplate(
            "Retiros del propietario",
            AccountRole.RETIROS
        ),

        // INGRESOS
        AccountTemplate(
            "Ventas",
            AccountRole.VENTAS,
            aliases = listOf("INGRESOS")
        ),

        AccountTemplate(
            "Devoluciones sobre ventas",
            AccountRole.DEVOLUCIONES_VENTAS
        ),

        AccountTemplate(
            "Descuentos sobre ventas",
            AccountRole.DESCUENTOS_VENTAS
        ),

        AccountTemplate(
            "Devoluciones y descuentos sobre ventas",
            AccountRole.DEVOLUCIONES_DESCUENTOS_VENTAS
        ),

        AccountTemplate(
            "Productos financieros",
            AccountRole.PRODUCTOS_FINANCIEROS
        ),

        AccountTemplate(
            "Otros productos",
            AccountRole.OTROS_PRODUCTOS
        ),

        // COSTOS Y GASTOS
        AccountTemplate(
            "Costo de ventas",
            AccountRole.COSTO_VENTAS_DIRECTO
        ),

        AccountTemplate(
            "Gastos de venta",
            AccountRole.GASTOS_VENTA
        ),

        AccountTemplate(
            "Gastos de administración",
            AccountRole.GASTOS_ADMINISTRACION
        ),

        AccountTemplate(
            "Gastos generales (PTU)",
            AccountRole.GASTOS_GENERALES
        ),

        AccountTemplate(
            "PTU del ejercicio",
            AccountRole.GASTOS_GENERALES
        ),

        AccountTemplate(
            "Participación de los trabajadores en las utilidades",
            AccountRole.GASTOS_GENERALES
        ),

        AccountTemplate(
            "Gastos financieros",
            AccountRole.GASTOS_FINANCIEROS
        ),

        AccountTemplate(
            "Otros gastos",
            AccountRole.OTROS_GASTOS
        ),

        AccountTemplate(
            "Depreciación contable",
            AccountRole.DEPRECIACION_CONTABLE
        ),

        AccountTemplate(
            "Costo por venta de activo fijo",
            AccountRole.COSTO_VENTA_ACTIVO_FIJO
        ),

        AccountTemplate(
            "ISR del ejercicio",
            AccountRole.IMPUESTOS_UTILIDAD,
            aliases = listOf("IMPUESTO SOBRE LA RENTA")
        ),

        AccountTemplate(
            "Impuestos a la utilidad",
            AccountRole.IMPUESTOS_UTILIDAD
        ),

        // CUENTAS AUXILIARES PARA EL MÉTODO DETALLADO DEL COSTO DE VENTAS
        AccountTemplate(
            "Inventario inicial",
            AccountRole.INVENTARIO_INICIAL
        ),

        AccountTemplate(
            "Compras",
            AccountRole.COMPRAS
        ),

        AccountTemplate(
            "Gastos de compra",
            AccountRole.GASTOS_COMPRA
        ),

        AccountTemplate(
            "Devoluciones sobre compras",
            AccountRole.DEVOLUCIONES_COMPRAS
        ),

        AccountTemplate(
            "Descuentos sobre compras",
            AccountRole.DESCUENTOS_COMPRAS
        ),

        AccountTemplate(
            "Inventario final",
            AccountRole.INVENTARIO_FINAL
        )
    )
}