package com.foodhub.user.service;

import com.foodhub.user.exception.AppException;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.UUID;

@Service
public class AvatarStorageService {

    private static final Map<String, String> ALLOWED_TYPES = Map.of(
            "image/jpeg", ".jpg",
            "image/jpg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp",
            "image/gif", ".gif"
    );

    @Value("${app.upload.avatar-dir:/app/uploads/avatars}")
    private String avatarDir;

    @Value("${app.upload.max-size-bytes:5242880}")
    private long maxSizeBytes;

    private Path rootLocation;

    @PostConstruct
    public void init() {
        try {
            this.rootLocation = Paths.get(avatarDir).toAbsolutePath().normalize();
            Files.createDirectories(this.rootLocation);
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể khởi tạo thư mục lưu ảnh đại diện", ex);
        }
    }

    public String storeAvatar(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "Vui lòng chọn tệp ảnh đại diện");
        }
        if (file.getSize() > maxSizeBytes) {
            throw new AppException(HttpStatus.PAYLOAD_TOO_LARGE, "Dung lượng ảnh vượt quá giới hạn 5MB");
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_TYPES.containsKey(contentType.toLowerCase())) {
            throw new AppException(HttpStatus.BAD_REQUEST, "Chỉ hỗ trợ định dạng ảnh JPG, PNG, WEBP hoặc GIF");
        }

        String ext = ALLOWED_TYPES.get(contentType.toLowerCase());
        String fileName = UUID.randomUUID() + ext;
        Path target = rootLocation.resolve(fileName).normalize();
        if (!target.startsWith(rootLocation)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "Tên tệp không hợp lệ");
        }

        try {
            Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "Không thể lưu ảnh đại diện, vui lòng thử lại");
        }
        return "/api/users/avatars/" + fileName;
    }

    public Resource loadAvatar(String fileName) {
        if (fileName == null || fileName.isBlank() || fileName.contains("..") || fileName.contains("/") || fileName.contains("\\")) {
            throw new AppException(HttpStatus.BAD_REQUEST, "Tên tệp ảnh không hợp lệ");
        }
        try {
            Path path = rootLocation.resolve(fileName).normalize();
            if (!path.startsWith(rootLocation) || !Files.exists(path)) {
                throw new AppException(HttpStatus.NOT_FOUND, "Không tìm thấy ảnh đại diện");
            }
            Resource resource = new UrlResource(path.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new AppException(HttpStatus.NOT_FOUND, "Không thể đọc ảnh đại diện");
            }
            return resource;
        } catch (MalformedURLException ex) {
            throw new AppException(HttpStatus.NOT_FOUND, "Không tìm thấy ảnh đại diện");
        }
    }

    public String detectContentType(String fileName) {
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".gif")) return "image/gif";
        return "image/jpeg";
    }
}
