package com.example.invoice_repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.invoice_model.FileMetadata;

@Repository
public interface FileRepository
        extends JpaRepository<FileMetadata, Long> {

    List<FileMetadata> findByUsername(String username);
}
