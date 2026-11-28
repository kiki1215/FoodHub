package com.foodhub.user.controller;

import com.foodhub.user.dto.ApiResponse;
import com.foodhub.user.dto.UpdateAvatarRequest;
import com.foodhub.user.dto.UpdateProfileRequest;
import com.foodhub.user.dto.UserResponse;
import com.foodhub.user.service.AvatarStorageService;
import com.foodhub.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/users")
@Tag(name = "user-controller", description = "Quản lý hồ sơ cá nhân và ảnh đại diện người dùng")
public class UserController {

    private final UserService userService;
    private final AvatarStorageService avatarStorageService;

    public UserController(UserService userService, AvatarStorageService avatarStorageService) {
        this.userService = userService;
        this.avatarStorageService = avatarStorageService;
    }

    @GetMapping("/me")
    @Operation(summary = "Xem thông tin hồ sơ cá nhân của người dùng đang đăng nhập")
    public ResponseEntity<ApiResponse<UserResponse>> getMyProfile(
            @RequestHeader("X-User-Id") Long currentUserId) {
        UserResponse profile = userService.getProfile(currentUserId);
        return ResponseEntity.ok(ApiResponse.ok("Lấy thông tin hồ sơ thành công", profile));
    }

    @PutMapping("/me")
    @Operation(summary = "Cập nhật hồ sơ cá nhân (chặn tự thay đổi số điện thoại)")
    public ResponseEntity<ApiResponse<UserResponse>> updateMyProfile(
            @RequestHeader("X-User-Id") Long currentUserId,
            @Valid @RequestBody UpdateProfileRequest request) {
        UserResponse updated = userService.updateProfile(currentUserId, request);
        return ResponseEntity.ok(ApiResponse.ok("Cập nhật hồ sơ cá nhân thành công", updated));
    }

    @PatchMapping("/me/avatar")
    @Operation(summary = "Cập nhật ảnh đại diện bằng đường dẫn URL")
    public ResponseEntity<ApiResponse<UserResponse>> updateMyAvatar(
            @RequestHeader("X-User-Id") Long currentUserId,
            @Valid @RequestBody UpdateAvatarRequest request) {
        UserResponse updated = userService.updateAvatar(currentUserId, request);
        return ResponseEntity.ok(ApiResponse.ok("Cập nhật ảnh đại diện thành công", updated));
    }

    @PostMapping(value = "/me/avatar-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Tải lên tệp ảnh đại diện mới (tối đa 5MB)")
    public ResponseEntity<ApiResponse<UserResponse>> uploadMyAvatar(
            @RequestHeader("X-User-Id") Long currentUserId,
            @RequestPart("file") MultipartFile file) {
        String avatarUrl = avatarStorageService.storeAvatar(file);
        UpdateAvatarRequest req = new UpdateAvatarRequest();
        req.setAvatarUrl(avatarUrl);
        UserResponse updated = userService.updateAvatar(currentUserId, req);
        return ResponseEntity.ok(ApiResponse.ok("Tải lên ảnh đại diện thành công", updated));
    }

    @GetMapping("/avatars/{fileName:.+}")
    @Operation(summary = "Phục vụ tệp ảnh đại diện tĩnh đã tải lên")
    public ResponseEntity<Resource> serveAvatar(@PathVariable String fileName) {
        Resource resource = avatarStorageService.loadAvatar(fileName);
        String contentType = avatarStorageService.detectContentType(fileName);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .cacheControl(CacheControl.maxAge(7, TimeUnit.DAYS).cachePublic())
                .body(resource);
    }
}
