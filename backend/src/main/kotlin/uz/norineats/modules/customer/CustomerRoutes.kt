package uz.norineats.modules.customer

import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import uz.norineats.core.errors.DataResponse
import uz.norineats.core.security.userId
import java.util.UUID

fun Route.customerRoutes(
    userRepository: UserRepository,
    addressRepository: AddressRepository,
) {
    authenticate("user-jwt") {
        get("/api/customer/me") {
            call.respond(DataResponse(userRepository.getById(call.userId()).toDto()))
        }

        patch("/api/customer/profile") {
            val request = call.receive<UpdateProfileRequest>()
            call.respond(DataResponse(userRepository.updateProfile(call.userId(), request).toDto()))
        }

        route("/api/customer/addresses") {
            get {
                call.respond(DataResponse(addressRepository.list(call.userId())))
            }
            post {
                val request = call.receive<CreateAddressRequest>()
                call.respond(DataResponse(addressRepository.create(call.userId(), request)))
            }
            patch("/{id}") {
                val addressId = UUID.fromString(call.parameters["id"])
                val request = call.receive<UpdateAddressRequest>()
                call.respond(DataResponse(addressRepository.update(call.userId(), addressId, request)))
            }
        }
    }
}

