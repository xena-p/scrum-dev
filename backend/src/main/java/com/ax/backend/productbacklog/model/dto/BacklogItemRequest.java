package com.ax.backend.productbacklog.model.dto;
import com.ax.backend.enums.Level;
import com.ax.backend.enums.Status;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;


public record BacklogItemRequest (
    @NotBlank @Size(max = 255) String title,
    @NotBlank @Size(max = 300) String requirements,
    @NotBlank @Size(max = 300) String story,
    Integer effort, //supports null which is needed for patch 
    Level priority,
    Level risk,
    Status status
) {}