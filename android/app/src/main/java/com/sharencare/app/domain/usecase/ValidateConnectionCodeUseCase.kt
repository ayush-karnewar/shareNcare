package com.sharencare.app.domain.usecase

import com.sharencare.app.data.repository.ConnectionRepository
import com.sharencare.app.data.repository.Result
import javax.inject.Inject

class ValidateConnectionCodeUseCase @Inject constructor(
    private val connectionRepository: ConnectionRepository
) {
    /** Returns the host nickname on success, null if code is valid but no nickname set. */
    suspend operator fun invoke(code: String): Result<String?> {
        if (code.length !in 4..8) return Result.Error("Code must be 4–8 characters")
        return connectionRepository.validateCode(code.uppercase())
    }
}
