package com.example.backend_spring.dto.reading;

import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ReadingProgressRequest {

    @Min(value = 1, message = "Số trang phải lớn hơn hoặc bằng 1")
    private Integer lastPage;

    @Min(value = 1, message = "Tổng số trang phải lớn hơn hoặc bằng 1")
    private Integer totalPages;
}
