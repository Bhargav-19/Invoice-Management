package com.example.invoice_controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PathVariable;

import com.example.invoice_dto.InvoiceRequestDTO;
import com.example.invoice_dto.InvoiceResponseDTO;
import com.example.invoice_model.Invoice;
import com.example.invoice_service.InvoiceService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/invoice")
public class InvoiceController {

	private InvoiceService invoiceservice;
	
	private static final Logger logger =
            LoggerFactory.getLogger(InvoiceController.class);
	
	public InvoiceController(InvoiceService invoiceservice) {
		this.invoiceservice=invoiceservice;
	}
	
	@PostMapping
	public ResponseEntity<InvoiceResponseDTO> createInvoice(@Valid @RequestBody InvoiceRequestDTO invoice) {
		InvoiceResponseDTO response =
				invoiceservice.createInvoice(invoice);
		
		logger.atInfo()
				.addKeyValue("eventName", "invoice_created")
				.addKeyValue("outcome", "success")
				.log("Invoice created");
		return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
	}
	
	@GetMapping
	public ResponseEntity<List<InvoiceResponseDTO>> getByPOandSid(@RequestParam Long poId,@RequestParam Long supplierId ){
		
		List<InvoiceResponseDTO> res= invoiceservice.getByPoandSid(poId,supplierId);

		logger.atInfo()
				.addKeyValue("eventName", "invoices_searched")
				.addKeyValue("resultCount", res.size())
				.log("Invoices retrieved");
		
		return ResponseEntity
                .status(HttpStatus.OK)
                .body(res);
	}

	@GetMapping("/{invoiceId}")
	public ResponseEntity<InvoiceResponseDTO> getByInvoiceId(@PathVariable Long invoiceId) {
		InvoiceResponseDTO response = invoiceservice.getByInvoiceId(invoiceId);

		logger.atInfo()
				.addKeyValue("eventName", "invoice_retrieved")
				.addKeyValue("invoiceId", invoiceId)
				.log("Invoice retrieved");

		return ResponseEntity
				.status(HttpStatus.OK)
				.body(response);
	}
}
