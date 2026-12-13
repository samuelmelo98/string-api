package com.stringtecnologia.api.venda

import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/vendas/kotlin")
class VendaKotlinController(
    private val service: VendaKotlinService
) {

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun criar(
        @RequestBody request: CriarVendaRequest
    ): VendaResponse = service.criar(request)

    @GetMapping("/{id}")
    fun buscar(
        @PathVariable id: Long
    ): VendaResponse = service.buscar(id)
}