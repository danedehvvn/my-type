package com.example.backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import com.example.backend.model.enums.ImageType;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class LocalImageStorageService {

    // 저장된 이미지 파일명 형식
    private static final Pattern KEY = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-"
                    + "[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png)"
    );

    private final Path root;

    public LocalImageStorageService(
            @Value("${heartbit.image.storage-root}")
            String directory
    ) {
        this.root = Path.of(directory)
                .toAbsolutePath()
                .normalize();
    }

    // 이미지 파일 저장
    public String save(ImageType type, byte[] content, String extension)
            throws IOException {

        // 1. UUID를 이용한 고유 파일명 생성
        String key = UUID.randomUUID() + "." + extension;

        // 2. 이미지 종류에 따른 저장 경로 검증
        Path target = resolve(type, key);

        // 3. 해당 이미지의 저장 디렉터리 생성
        Files.createDirectories(target.getParent());

        // 4. 기존 파일을 덮어쓰지 않도록 신규 파일 생성
        Files.createFile(target);


        try {
            // 5. 이미지 데이터 저장
            Files.write(
                    target,
                    content,
                    StandardOpenOption.WRITE,
                    LinkOption.NOFOLLOW_LINKS
            );

            return key;

        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(target);
            } catch (IOException cleanup) {
                e.addSuppressed(cleanup);
            }

            throw e;
        }
    }

    // 이미지 파일 조회
    public byte[] read(ImageType type, String key) throws IOException {

        try (InputStream in = Files.newInputStream(
                resolve(type, key),
                LinkOption.NOFOLLOW_LINKS
        )) {
            return in.readAllBytes();
        }
    }

    // 이미지 파일 삭제
    public void delete(ImageType type, String key) throws IOException {

        Files.deleteIfExists(resolve(type, key));
    }

    // 파일명 및 저장 경로 검증
    private Path resolve(ImageType type, String key) throws IOException {

        // 1. 이미지 종류 검증
        if (type == null) {
            throw new IOException("올바르지 않은 이미지 종류입니다.");
        }

        // 2. 기존 파일명 형식 검증 유지
        if (key == null || !KEY.matcher(key).matches()) {
            throw new IOException("올바르지 않은 이미지 파일명입니다.");
        }

        // 3. 이미지 종류에 따른 디렉터리 구성
        Path directory = root.resolve(type.getDirectory()).normalize();

        // 4. 저장소 외부 경로 접근 방지
        if (!directory.startsWith(root)) {
            throw new IOException("올바르지 않은 이미지 디렉터리입니다.");
        }

        // 5. 최종 파일 경로 구성
        Path path = directory.resolve(key).normalize();

        // 6. 해당 종류의 디렉터리 외부 접근 방지
        if (!path.startsWith(directory)) {
            throw new IOException("올바르지 않은 이미지 경로입니다.");
        }

        return path;
    }
}