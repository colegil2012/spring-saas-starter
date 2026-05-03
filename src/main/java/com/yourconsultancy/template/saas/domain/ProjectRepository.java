package com.yourconsultancy.template.saas.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ProjectRepository extends MongoRepository<Project, String> {
    Page<Project> findByOwnerId(String ownerId, Pageable pageable);
    Page<Project> findByOwnerIdAndStatus(String ownerId, Project.Status status, Pageable pageable);
}
