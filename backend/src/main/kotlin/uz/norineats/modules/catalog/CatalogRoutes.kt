package uz.norineats.modules.catalog

import io.ktor.server.application.call
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import uz.norineats.core.errors.DataResponse
import java.util.UUID

fun Route.catalogRoutes(catalogRepository: CatalogRepository) {
    get("/api/restaurants") {
        call.respond(DataResponse(catalogRepository.listRestaurants()))
    }

    get("/api/restaurants/{id}") {
        call.respond(DataResponse(catalogRepository.getRestaurant(UUID.fromString(call.parameters["id"]))))
    }

    get("/api/restaurants/{id}/menu") {
        call.respond(DataResponse(catalogRepository.menu(UUID.fromString(call.parameters["id"]))))
    }
}

