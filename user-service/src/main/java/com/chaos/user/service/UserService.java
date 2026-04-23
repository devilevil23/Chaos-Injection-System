package com.chaos.user.service;

import com.chaos.user.dto.UserRequest;
import com.chaos.user.dto.UserResponse;
import com.chaos.user.entity.User;
import com.chaos.user.repository.UserRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class UserService {

    private final UserRepository repo;

    public UserService(UserRepository repo) {
        this.repo = repo;
    }

    public List<UserResponse> findAll() {
        return repo.findAll().stream().map(UserResponse::from).toList();
    }

    @Cacheable(value = "users", key = "#id")
    public UserResponse findById(Long id) {
        return repo.findById(id)
                .map(UserResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found: " + id));
    }

    @CacheEvict(value = "users", allEntries = true)
    public UserResponse create(UserRequest req) {
        if (repo.existsByEmail(req.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered: " + req.email());
        }
        User user = new User(req.name(), req.email());
        return UserResponse.from(repo.save(user));
    }

    @CacheEvict(value = "users", key = "#id")
    public UserResponse update(Long id, UserRequest req) {
        User user = repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found: " + id));
        user.setName(req.name());
        user.setEmail(req.email());
        return UserResponse.from(repo.save(user));
    }

    @CacheEvict(value = "users", key = "#id")
    public void delete(Long id) {
        if (!repo.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found: " + id);
        }
        repo.deleteById(id);
    }
}
