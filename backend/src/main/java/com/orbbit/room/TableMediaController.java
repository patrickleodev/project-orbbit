package com.orbbit.room;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.UUID;

@RestController
@RequestMapping("/api/rooms/{roomId}/tables/{tableId}/images")
public class TableMediaController {
    private final TableMediaService tableMediaService;

    public TableMediaController(TableMediaService tableMediaService) {
        this.tableMediaService = tableMediaService;
    }

    @GetMapping
    public TableMediaSnapshot getMedia(@PathVariable String roomId, @PathVariable String tableId) {
        return tableMediaService.getMedia(roomId, tableId);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<TableMediaSnapshot> uploadImage(
            @PathVariable String roomId,
            @PathVariable String tableId,
            @RequestParam("image") MultipartFile image,
            Principal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(tableMediaService.uploadImage(roomId, tableId, principal.getName(), image));
    }

    @GetMapping("/{imageId}")
    public ResponseEntity<byte[]> getImage(
            @PathVariable String roomId,
            @PathVariable String tableId,
            @PathVariable UUID imageId
    ) {
        TableMediaSnapshot.ImageContent image = tableMediaService.getImage(roomId, tableId, imageId);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(image.contentType()));
        headers.setContentDisposition(ContentDisposition.inline()
                .filename(image.fileName(), StandardCharsets.UTF_8)
                .build());
        headers.setCacheControl("private, max-age=3600");
        return new ResponseEntity<>(image.content(), headers, HttpStatus.OK);
    }

    @PostMapping("/{imageId}/callouts")
    public TableMediaSnapshot addCallout(
            @PathVariable String roomId,
            @PathVariable String tableId,
            @PathVariable UUID imageId,
            @Valid @RequestBody CalloutRequest request,
            Principal principal
    ) {
        return tableMediaService.addCallout(roomId, tableId, imageId, principal.getName(),
                new TableMediaSnapshot.CalloutRequest(
                        request.label(), request.description(), request.x(), request.y()
                ));
    }

    @DeleteMapping("/{imageId}/callouts/{calloutId}")
    public TableMediaSnapshot removeCallout(
            @PathVariable String roomId,
            @PathVariable String tableId,
            @PathVariable UUID imageId,
            @PathVariable UUID calloutId,
            Principal principal
    ) {
        return tableMediaService.removeCallout(roomId, tableId, imageId, calloutId, principal.getName());
    }

    public record CalloutRequest(
            @NotBlank @Size(max = 80) String label,
            @Size(max = 400) String description,
            double x,
            double y
    ) {
    }
}
