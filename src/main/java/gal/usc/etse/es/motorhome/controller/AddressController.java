package gal.usc.etse.es.motorhome.controller;

import gal.usc.etse.es.motorhome.model.dto.AddressResponse;
import gal.usc.etse.es.motorhome.service.AddressService;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Validated
@RequestMapping("/addresses")
public class AddressController {
    private final AddressService addresses;

    public AddressController(AddressService addresses) {
        this.addresses = addresses;
    }

    @GetMapping
    public List<AddressResponse> search(@RequestParam @Size(min = 3, max = 200) String q) {
        return addresses.search(q);
    }
}
