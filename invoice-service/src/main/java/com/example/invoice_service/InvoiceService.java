package com.example.invoice_service;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import com.example.invoice_dto.InvoiceRequestDTO;
import com.example.invoice_dto.InvoiceResponseDTO;
import com.example.invoice_exception.DuplicateInvoiceException;
import com.example.invoice_exception.InvoiceNotFoundException;
import com.example.invoice_mapper.InvoiceMapper;
import com.example.invoice_model.Invoice;
import com.example.invoice_repository.InvoiceRepository;

@Service
public class InvoiceService {

	private InvoiceRepository invoiceRepo;
	private final InvoiceMapper invoiceMapper;

	
	public InvoiceService(InvoiceRepository invoiceRepo,InvoiceMapper invoiceMapper) {
		this.invoiceRepo=invoiceRepo;
		 this.invoiceMapper = invoiceMapper;
	}
	
	public InvoiceResponseDTO createInvoice(InvoiceRequestDTO request) {
		Invoice invoice = invoiceMapper.toEntity(request);
		
		 if (invoiceRepo.existsByInvoiceNumber(
	                request.getInvoiceNumber())) {

	            throw new DuplicateInvoiceException(
	                    "Invoice already exists: "
	                    + request.getInvoiceNumber()
	            );
	        }
		Invoice savedInvoice = invoiceRepo.save(invoice);
		return invoiceMapper.toResponseDTO(savedInvoice);
	}
	
	
	public List<InvoiceResponseDTO> getByPoandSid(Long poId,Long sId) {
		
		List<Invoice> inv = invoiceRepo.findByPoIdAndSupplierId(poId,sId);
		return  inv.stream()
	            .map(invoiceMapper::toResponseDTO)
	            .toList();
	}

	public InvoiceResponseDTO getByInvoiceId(Long invoiceId) {
		Invoice invoice = invoiceRepo.findById(invoiceId)
				.orElseThrow(() -> new InvoiceNotFoundException(
						"Invoice not found with ID: " + invoiceId));
		return invoiceMapper.toResponseDTO(invoice);
	}
}
