package com.dating.user.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/** ResolveOrCreate* 统一返回。 */
@Data
@AllArgsConstructor
public class ResolveResult {
    private long userId;
    private boolean pending;
}
