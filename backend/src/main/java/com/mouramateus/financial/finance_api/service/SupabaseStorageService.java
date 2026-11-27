package com.mouramateus.financial.finance_api.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Slf4j
@Service
public class SupabaseStorageService {

    private final RestTemplate restTemplate;

    @Value("${supabase.url}")
    private String supabaseUrl;

    @Value("${supabase.service-role-key}")
    private String serviceRoleKey;

    @Value("${supabase.storage-bucket}")
    private String bucket;

    public SupabaseStorageService(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    // O Content-Type e o nome do arquivo são decididos pelo servidor (ver
    // UserController), nunca repassados do cliente — por isso o nome aqui só
    // contém caracteres seguros e pode ir direto na URL.
    public String uploadFile(byte[] content, String contentType, String fileName) {
        String uploadUrl = supabaseUrl + "/storage/v1/object/" + bucket + "/" + fileName;

        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Bearer " + serviceRoleKey);
        headers.set("apikey", serviceRoleKey);
        headers.set("x-upsert", "true");
        headers.setContentType(MediaType.parseMediaType(contentType));

        HttpEntity<byte[]> request = new HttpEntity<>(content, headers);
        restTemplate.exchange(uploadUrl, HttpMethod.PUT, request, String.class);

        return publicPrefix() + fileName;
    }

    // Apaga a foto anterior (melhor esforço: falha aqui não deve derrubar o upload).
    // Só mexe em URLs que apontam para o bucket deste app.
    public void deleteByPublicUrl(String publicUrl) {
        if (publicUrl == null || !publicUrl.startsWith(publicPrefix())) {
            return;
        }

        String fileName = publicUrl.substring(publicPrefix().length());
        if (fileName.isBlank() || fileName.contains("..")) {
            return;
        }

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("Authorization", "Bearer " + serviceRoleKey);
            headers.set("apikey", serviceRoleKey);
            restTemplate.exchange(
                    supabaseUrl + "/storage/v1/object/" + bucket + "/" + fileName,
                    HttpMethod.DELETE, new HttpEntity<>(headers), String.class);
        } catch (RuntimeException e) {
            log.warn("Não foi possível apagar a foto anterior do storage", e);
        }
    }

    private String publicPrefix() {
        return supabaseUrl + "/storage/v1/object/public/" + bucket + "/";
    }
}
