package com.stringtecnologia.api.venda

import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.data.domain.Sort
import org.springframework.data.web.PagedModel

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

    @GetMapping
    fun listar(
        @PageableDefault(
            size = 10,
            sort = ["id"],
            direction = Sort.Direction.DESC
        )
        pageable: Pageable
    ): PagedModel<VendaResponse> =
        PagedModel(service.listar(pageable))
}