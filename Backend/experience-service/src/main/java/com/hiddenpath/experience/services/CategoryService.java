package com.hiddenpath.experience.services;

import com.hiddenpath.experience.entities.Category;
import com.hiddenpath.experience.repositories.CategoryRepository;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final ExperienceRepository experienceRepository;

    @Transactional
    public Category create(String name) {
        String clean = clean(name);
        if (categoryRepository.existsByNameIgnoreCase(clean)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette categorie existe deja.");
        }
        Category category = new Category();
        category.setName(clean);
        return categoryRepository.save(category);
    }

    @Transactional(readOnly = true)
    public List<Category> findAll() {
        return categoryRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Category findById(UUID id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Categorie introuvable."));
    }

    @Transactional
    public Category update(UUID id, String name) {
        Category category = findById(id);
        String clean = clean(name);
        if (categoryRepository.existsByNameIgnoreCaseAndIdNot(clean, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette categorie existe deja.");
        }
        category.setName(clean);
        return categoryRepository.save(category);
    }

    @Transactional
    public void delete(UUID id) {
        Category category = findById(id);
        if (experienceRepository.existsByCategory_Id(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Categorie utilisee par des experiences, suppression impossible.");
        }
        categoryRepository.delete(category);
    }

    private String clean(String name) {
        if (name == null || name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Le nom de la categorie est obligatoire.");
        }
        return name.trim();
    }
}