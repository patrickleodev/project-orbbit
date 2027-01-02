package com.orbbit.room;

import com.orbbit.account.UserProfileService;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class TableMediaService {
    private static final long MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    private static final int MAX_IMAGE_DIMENSION = 10_000;
    private static final long MAX_IMAGE_PIXELS = 20_000_000;

    private final TopicTableRepository tableRepository;
    private final RoomAvatarRepository avatarRepository;
    private final TableImageRepository imageRepository;
    private final ImageTopicCalloutRepository calloutRepository;
    private final UserProfileService profileService;
    private final SimpMessagingTemplate messagingTemplate;

    public TableMediaService(TopicTableRepository tableRepository,
                             RoomAvatarRepository avatarRepository,
                             TableImageRepository imageRepository,
                             ImageTopicCalloutRepository calloutRepository,
                             UserProfileService profileService,
                             SimpMessagingTemplate messagingTemplate) {
        this.tableRepository = tableRepository;
        this.avatarRepository = avatarRepository;
        this.imageRepository = imageRepository;
        this.calloutRepository = calloutRepository;
        this.profileService = profileService;
        this.messagingTemplate = messagingTemplate;
    }

    @Transactional(readOnly = true)
    public TableMediaSnapshot getMedia(String roomId, String tableId) {
        requireTable(roomId, tableId);
        return snapshot(roomId, tableId);
    }

    @Transactional
    public TableMediaSnapshot uploadImage(String roomId, String tableId, String username, MultipartFile image) {
        requireTable(roomId, tableId);
        requireSeatedMember(roomId, tableId, username);
        if (image == null || image.isEmpty() || image.getSize() > MAX_IMAGE_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an image up to 5 MB.");
        }

        byte[] content;
        try {
            content = image.getBytes();
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The image could not be read.", exception);
        }

        String contentType = validateImage(content);
        String fileName = safeFileName(image.getOriginalFilename());
        imageRepository.saveAndFlush(new TableImageEntity(
                roomId, tableId, fileName, contentType, content, username
        ));
        return publishSnapshot(roomId, tableId);
    }

    @Transactional(readOnly = true)
    public TableMediaSnapshot.ImageContent getImage(String roomId, String tableId, UUID imageId) {
        requireTable(roomId, tableId);
        TableImageEntity image = imageRepository.findByIdAndRoomIdAndTableId(imageId, roomId, tableId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Image not found."));
        return new TableMediaSnapshot.ImageContent(image.getFileName(), image.getContentType(), image.getContent());
    }

    @Transactional
    public TableMediaSnapshot addCallout(String roomId, String tableId, UUID imageId, String username,
                                         TableMediaSnapshot.CalloutRequest request) {
        requireTable(roomId, tableId);
        requireSeatedMember(roomId, tableId, username);
        if (request == null || request.label() == null || request.description() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Callout details are required.");
        }
        String label = request.label().trim();
        String description = request.description().trim();
        if (label.isEmpty() || label.length() > 80 || description.length() > 400) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a label up to 80 and details up to 400 characters.");
        }
        if (!isPercentage(request.x()) || !isPercentage(request.y())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Callout positions must be percentages from 0 to 100.");
        }
        TableImageEntity image = imageRepository.findByIdAndRoomIdAndTableId(imageId, roomId, tableId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Image not found."));
        calloutRepository.saveAndFlush(new ImageTopicCalloutEntity(
                image, label, description, request.x(), request.y(), username
        ));
        return publishSnapshot(roomId, tableId);
    }

    @Transactional
    public TableMediaSnapshot removeCallout(String roomId, String tableId, UUID imageId, UUID calloutId,
                                             String username) {
        requireTable(roomId, tableId);
        requireSeatedMember(roomId, tableId, username);
        if (imageRepository.findByIdAndRoomIdAndTableId(imageId, roomId, tableId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Image not found.");
        }
        ImageTopicCalloutEntity callout = calloutRepository.findByIdAndImageId(calloutId, imageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Callout not found."));
        calloutRepository.delete(callout);
        return publishSnapshot(roomId, tableId);
    }

    private TableMediaSnapshot publishSnapshot(String roomId, String tableId) {
        TableMediaSnapshot current = snapshot(roomId, tableId);
        messagingTemplate.convertAndSend(
                "/topic/rooms/" + roomId + "/tables/" + tableId + "/media",
                current
        );
        return current;
    }

    private TableMediaSnapshot snapshot(String roomId, String tableId) {
        List<TableMediaSnapshot.TableImage> images = imageRepository
                .findAllByRoomIdAndTableIdOrderByCreatedAtAscIdAsc(roomId, tableId).stream()
                .map(image -> new TableMediaSnapshot.TableImage(
                        image.getId(),
                        image.getFileName(),
                        image.getContentType(),
                        "/api/rooms/" + roomId + "/tables/" + tableId + "/images/" + image.getId(),
                        image.getCreatedBy(),
                        image.getCreatedAt(),
                        calloutRepository.findAllByImageIdOrderByCreatedAtAscIdAsc(image.getId()).stream()
                                .map(callout -> new TableMediaSnapshot.TopicCallout(
                                        callout.getId(),
                                        callout.getLabel(),
                                        callout.getDescription(),
                                        callout.getX(),
                                        callout.getY(),
                                        callout.getCreatedBy(),
                                        callout.getCreatedAt()
                                ))
                                .toList()
                ))
                .toList();
        return new TableMediaSnapshot(images);
    }

    private void requireTable(String roomId, String tableId) {
        if (tableRepository.findByIdAndRoomId(tableId, roomId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "That table was not found in this room.");
        }
    }

    private void requireSeatedMember(String roomId, String tableId, String username) {
        if (username == null || avatarRepository
                .findByRoomIdAndSeatedTableIdAndProfileUsername(roomId, tableId, username).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Sit at this table before sharing media.");
        }
    }

    private String validateImage(byte[] content) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            if (input == null) {
                throw invalidImage();
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw invalidImage();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > MAX_IMAGE_DIMENSION || height > MAX_IMAGE_DIMENSION
                        || (long) width * height > MAX_IMAGE_PIXELS) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image dimensions are too large.");
                }
                if (format.equals("png")) {
                    return "image/png";
                }
                if (format.equals("jpeg") || format.equals("jpg")) {
                    return "image/jpeg";
                }
                throw invalidImage();
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The file is not a valid PNG or JPEG image.", exception);
        }
    }

    private ResponseStatusException invalidImage() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only valid PNG and JPEG images are supported.");
    }

    private String safeFileName(String originalName) {
        if (originalName == null || originalName.isBlank()) {
            return "shared-image";
        }
        String name = originalName.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        name = name.replaceAll("[^A-Za-z0-9._ -]", "_").trim();
        return name.isEmpty() ? "shared-image" : name.substring(0, Math.min(name.length(), 120));
    }

    private boolean isPercentage(double value) {
        return Double.isFinite(value) && value >= 0.0 && value <= 100.0;
    }
}
