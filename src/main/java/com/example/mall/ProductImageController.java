package com.example.mall;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;

@RestController
class ProductImageController {

    private static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final int MAX_DIMENSION = 2500;
    private final ProductService products;
    private final AdminAccess access;

    ProductImageController(ProductService products, AdminAccess access) {
        this.products = products;
        this.access = access;
    }

    @PostMapping(value = "/admin/products/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void upload(@PathVariable("id") long id, @RequestParam("image") MultipartFile file,
                @SessionAttribute(name = UserController.LOGIN_USER, required = false) RegisteredUser user) {
        access.requireAdmin(user);
        if (id <= 0 || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请选择商品和照片");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "照片不能超过 5 MB");
        }
        if (!products.saveImage(id, readImage(file))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "商品不存在");
        }
    }

    @GetMapping("/products/{id}/image")
    ResponseEntity<byte[]> image(@PathVariable("id") long id) {
        var image = products.findImage(id);
        if (image == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.contentType()))
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(image.data());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<Void> uploadTooLarge() {
        return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE).build();
    }

    private ProductRepository.ProductImage readImage(MultipartFile file) {
        try (var source = file.getInputStream(); var input = new MemoryCacheImageInputStream(source)) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw invalidImage();
            }
            var reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!format.equals("png") && !format.equals("jpeg")) {
                    throw invalidImage();
                }
                reader.setInput(input, true, true);
                if (reader.getWidth(0) > MAX_DIMENSION || reader.getHeight(0) > MAX_DIMENSION) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "照片宽高不能超过 2500 像素");
                }
                // 重新编码，保留像素，丢弃原文件的元数据和附加内容。
                var output = new ByteArrayOutputStream();
                if (!ImageIO.write(reader.read(0), format, output)) {
                    throw invalidImage();
                }
                if (output.size() > MAX_BYTES) {
                    throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "照片处理后超过 5 MB");
                }
                return new ProductRepository.ProductImage("image/" + format, output.toByteArray());
            } finally {
                reader.dispose();
            }
        } catch (IOException error) {
            throw invalidImage();
        }
    }

    private ResponseStatusException invalidImage() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "请上传有效的 JPG 或 PNG 照片");
    }
}
