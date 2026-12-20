package com.migestor.decomood.backend.service;

import com.migestor.decomood.backend.entity.Cliente;
import com.migestor.decomood.backend.repository.ClienteRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ClienteService {

    @Autowired
    ClienteRepository clienteRepository;

    public void nuevoCliente(String nombre, String direccion, String dni) throws Exception {
        // Al usar jakarta validation no necesitamos validar si estan vacio o no los campos.
        clienteRepository.save(new Cliente(nombre, direccion, dni));
    }

    public List<Cliente> listarClientes(){
        return clienteRepository.findAll();
    }
}
