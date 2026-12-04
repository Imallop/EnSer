package gal.usc.etse.es.motorhome.service;

import org.springframework.security.access.prepost.PreAuthorize;
import gal.usc.etse.es.motorhome.repository.PublicationRepository;

import gal.usc.etse.es.motorhome.exception.ResourceNotFoundException;
import gal.usc.etse.es.motorhome.model.dto.MotorbikeRequest;
import gal.usc.etse.es.motorhome.model.dto.MotorbikeResponse;
import gal.usc.etse.es.motorhome.model.entity.Motorbike;
import gal.usc.etse.es.motorhome.model.entity.User;
import gal.usc.etse.es.motorhome.repository.MotorbikeRepository;
import gal.usc.etse.es.motorhome.repository.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@PreAuthorize("isAuthenticated()")
@Transactional(readOnly = true)
public class MotorbikeService {
    private final MotorbikeRepository motorbikes;
    private final UserRepository users;
    private final PublicationRepository publications;

    public MotorbikeService(MotorbikeRepository motorbikes, UserRepository users,
            PublicationRepository publications) {
        this.motorbikes = motorbikes;
        this.users = users;
        this.publications = publications;
    }

    @Transactional
    public MotorbikeResponse create(@NotNull @Valid MotorbikeRequest request) {
        User owner = requireOwner(ResourceAccess.username());
        PhotoValidation.validate(request.photo());
        Motorbike motorbike = new Motorbike(owner, request.brand(), request.model(), request.year());
        motorbike.setPhoto(request.photo());
        applySpecifications(motorbike, request);
        return MotorbikeResponse.from(motorbikes.save(motorbike));
    }

    public MotorbikeResponse findById(@NotNull Long id) {
        return MotorbikeResponse.from(requireMotorbike(id));
    }

    public Page<MotorbikeResponse> list(Pageable pageable) {
        return motorbikes.findAll(pageable).map(MotorbikeResponse::from);
    }

    @Transactional
    public MotorbikeResponse update(@NotNull Long id, @NotNull @Valid MotorbikeRequest request) {
        Motorbike motorbike = requireMotorbike(id);
        ResourceAccess.requireOwner(motorbike.getOwner().getUsername());
        PhotoValidation.validate(request.photo());
        motorbike.setPhoto(request.photo());
        applySpecifications(motorbike, request);
        motorbike.setBrand(request.brand());
        motorbike.setModel(request.model());
        motorbike.setYear(request.year());
        return MotorbikeResponse.from(motorbikes.save(motorbike));
    }

    @Transactional
    public void delete(@NotNull Long id) {
        Motorbike motorbike = motorbikes.findForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("La moto no existe"));
        ResourceAccess.requireOwner(motorbike.getOwner().getUsername());
        publications.detachMotorbike(id);
        motorbikes.delete(motorbike);
    }

    private void applySpecifications(Motorbike motorbike, MotorbikeRequest request) {
        motorbike.setDisplacementCc(request.displacementCc());
        motorbike.setPowerCv(request.powerCv());
        motorbike.setWeightKg(request.weightKg());
        motorbike.setCategory(request.category());
        motorbike.setDescription(request.description());
    }

    private User requireOwner(String username) {
        return users.findById(username)
                .orElseThrow(() -> new ResourceNotFoundException("El propietario no existe"));
    }

    private Motorbike requireMotorbike(Long id) {
        return motorbikes.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("La moto no existe"));
    }
}
