package com.tlm.storecollab.utils;

import com.tlm.storecollab.StoreCollabApplication;
import com.tlm.storecollab.config.minio.MinioConfig;
import com.tlm.storecollab.config.minio.MinioProperties;
import com.tlm.storecollab.utils.minio.MinioUtils;
import io.minio.ObjectWriteResponse;
import io.minio.Result;
import io.minio.messages.Bucket;
import io.minio.messages.Item;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;

import java.io.*;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = StoreCollabApplication.class)
@Import({MinioProperties.class, MinioConfig.class, MinioUtils.class})
@ActiveProfiles("local")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class MinioTest {

    @Autowired
    private MinioUtils minioUtils;

    private static final String TEST_BUCKET = "test-bucket-for-minio-utils";
    private static final String OBJECT_NAME = "test-object.txt";
    private static final String FOLDER_NAME = "test-folder/";
    private static final String PREFIX = "test-prefix/";
    private static final String CONTENT = "Hello, MinIO Test!";

    @BeforeEach
    void setUp() throws Exception {
        if (!minioUtils.bucketExists(TEST_BUCKET)) {
            Method createBucketMethod = MinioUtils.class.getDeclaredMethod("createBucket", String.class);
            createBucketMethod.setAccessible(true);
            createBucketMethod.invoke(minioUtils, TEST_BUCKET);
        }
    }

    @AfterEach
    void tearDown() {
        try {
            List<Item> objects = minioUtils.getAllObjectsByPrefix(TEST_BUCKET, "", true);
            for (Item item : objects) {
                minioUtils.removeFile(TEST_BUCKET, item.objectName());
            }
        } catch (Exception e) {
            // ignore cleanup errors
        }
    }

    @Test
    @Order(1)
    @DisplayName("测试bucketExists - 存在的bucket返回true，不存在的返回false")
    void testBucketExists() {
        assertTrue(minioUtils.bucketExists(TEST_BUCKET));
        assertFalse(minioUtils.bucketExists("non-existent-bucket-12345"));
    }

    @Test
    @Order(2)
    @DisplayName("测试getAllBuckets和getBucket")
    void testGetAllBucketsAndGetBucket() {
        List<Bucket> buckets = minioUtils.getAllBuckets();
        assertNotNull(buckets);
        assertFalse(buckets.isEmpty());

        Optional<Bucket> bucketOpt = minioUtils.getBucket(TEST_BUCKET);
        assertTrue(bucketOpt.isPresent());
        assertEquals(TEST_BUCKET, bucketOpt.get().name());

        Optional<Bucket> nonExistent = minioUtils.getBucket("non-existent-bucket-12345");
        assertFalse(nonExistent.isPresent());
    }

    @Test
    @Order(3)
    @DisplayName("测试createBucket（反射调用）和removeBucket")
    void testCreateAndRemoveBucket() throws Exception {
        String newBucket = "test-temp-bucket-123";
        try {
            Method createBucketMethod = MinioUtils.class.getDeclaredMethod("createBucket", String.class);
            createBucketMethod.setAccessible(true);
            createBucketMethod.invoke(minioUtils, newBucket);

            assertTrue(minioUtils.bucketExists(newBucket));

            List<Item> objects = minioUtils.getAllObjectsByPrefix(newBucket, "", true);
            for (Item item : objects) {
                minioUtils.removeFile(newBucket, item.objectName());
            }

            minioUtils.removeBucket(newBucket);
            assertFalse(minioUtils.bucketExists(newBucket));
        } finally {
            if (minioUtils.bucketExists(newBucket)) {
                try {
                    List<Item> objects = minioUtils.getAllObjectsByPrefix(newBucket, "", true);
                    for (Item item : objects) {
                        minioUtils.removeFile(newBucket, item.objectName());
                    }
                    minioUtils.removeBucket(newBucket);
                } catch (Exception ignored) {
                }
            }
        }
    }

    @Test
    @Order(4)
    @DisplayName("测试通过InputStream上传文件和isObjectExist")
    void testUploadFileByStreamAndIsObjectExist() {
        InputStream stream = new ByteArrayInputStream(CONTENT.getBytes(StandardCharsets.UTF_8));
        ObjectWriteResponse response = minioUtils.uploadFile(TEST_BUCKET, OBJECT_NAME, stream);
        assertNotNull(response);
        assertEquals(TEST_BUCKET, response.bucket());

        assertTrue(minioUtils.isObjectExist(TEST_BUCKET, OBJECT_NAME));
        assertFalse(minioUtils.isObjectExist(TEST_BUCKET, "not-exist-object.txt"));
    }

    @Test
    @Order(5)
    @DisplayName("测试通过MultipartFile上传文件")
    void testUploadFileByMultipartFile() {
        MockMultipartFile multipartFile = new MockMultipartFile(
                "file", "multipart.txt", "text/plain", CONTENT.getBytes(StandardCharsets.UTF_8));

        ObjectWriteResponse response = minioUtils.uploadFile(TEST_BUCKET, multipartFile, "multipart-object.txt", "text/plain");
        assertNotNull(response);
        assertTrue(minioUtils.isObjectExist(TEST_BUCKET, "multipart-object.txt"));
    }

    @Test
    @Order(6)
    @DisplayName("测试通过本地文件路径上传文件")
    void testUploadFileByLocalFile() throws Exception {
        File tempFile = File.createTempFile("minio-test", ".txt");
        tempFile.deleteOnExit();
        try (FileOutputStream fos = new FileOutputStream(tempFile)) {
            fos.write(CONTENT.getBytes(StandardCharsets.UTF_8));
        }

        ObjectWriteResponse response = minioUtils.uploadFile(TEST_BUCKET, "local-file-object.txt", tempFile.getAbsolutePath());
        assertNotNull(response);
        assertTrue(minioUtils.isObjectExist(TEST_BUCKET, "local-file-object.txt"));

        tempFile.delete();
    }

    @Test
    @Order(7)
    @DisplayName("测试getObject获取文件流")
    void testGetObject() throws Exception {
        InputStream uploadStream = new ByteArrayInputStream(CONTENT.getBytes(StandardCharsets.UTF_8));
        minioUtils.uploadFile(TEST_BUCKET, OBJECT_NAME, uploadStream);

        try (InputStream resultStream = minioUtils.getObject(TEST_BUCKET, OBJECT_NAME)) {
            assertNotNull(resultStream);
            String result = inputStreamToString(resultStream);
            assertEquals(CONTENT, result);
        }
    }

    @Test
    @Order(8)
    @DisplayName("测试断点下载getObject(offset, length)")
    void testGetObjectWithRange() throws Exception {
        String content = "Hello, World!";
        InputStream uploadStream = new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
        minioUtils.uploadFile(TEST_BUCKET, "range-object.txt", uploadStream);

        try (InputStream resultStream = minioUtils.getObject(TEST_BUCKET, "range-object.txt", 0, 5)) {
            assertNotNull(resultStream);
            String result = inputStreamToString(resultStream);
            assertEquals("Hello", result);
        }
    }

    @Test
    @Order(9)
    @DisplayName("测试getFileStatusInfo")
    void testGetFileStatusInfo() {
        InputStream stream = new ByteArrayInputStream(CONTENT.getBytes(StandardCharsets.UTF_8));
        minioUtils.uploadFile(TEST_BUCKET, OBJECT_NAME, stream);

        String info = minioUtils.getFileStatusInfo(TEST_BUCKET, OBJECT_NAME);
        assertNotNull(info);
        assertTrue(info.contains(OBJECT_NAME));
    }

    @Test
    @Order(10)
    @DisplayName("测试listObjects和getAllObjectsByPrefix")
    void testListAndGetObjectsByPrefix() {
        InputStream stream1 = new ByteArrayInputStream("content1".getBytes(StandardCharsets.UTF_8));
        InputStream stream2 = new ByteArrayInputStream("content2".getBytes(StandardCharsets.UTF_8));
        minioUtils.uploadFile(TEST_BUCKET, PREFIX + "file1.txt", stream1);
        minioUtils.uploadFile(TEST_BUCKET, PREFIX + "file2.txt", stream2);

        List<Item> items = minioUtils.getAllObjectsByPrefix(TEST_BUCKET, PREFIX, true);
        assertNotNull(items);
        assertEquals(2, items.size());

        Iterable<Result<Item>> results = minioUtils.listObjects(TEST_BUCKET, PREFIX, true);
        assertNotNull(results);
        int count = 0;
        for (Result<Item> result : results) {
            count++;
        }
        assertEquals(2, count);

        List<Item> emptyItems = minioUtils.getAllObjectsByPrefix(TEST_BUCKET, "non-existent-prefix/", true);
        assertTrue(emptyItems.isEmpty());
    }

    @Test
    @Order(11)
    @DisplayName("测试createDir和isFolderExist")
    void testCreateDirAndIsFolderExist() {
        ObjectWriteResponse response = minioUtils.createDir(TEST_BUCKET, FOLDER_NAME);
        assertNotNull(response);
        assertTrue(minioUtils.isFolderExist(TEST_BUCKET, FOLDER_NAME));
        assertFalse(minioUtils.isFolderExist(TEST_BUCKET, "non-existent-folder/"));
    }

    @Test
    @Order(12)
    @DisplayName("测试copyFile")
    void testCopyFile() {
        InputStream stream = new ByteArrayInputStream(CONTENT.getBytes(StandardCharsets.UTF_8));
        minioUtils.uploadFile(TEST_BUCKET, OBJECT_NAME, stream);

        ObjectWriteResponse response = minioUtils.copyFile(TEST_BUCKET, OBJECT_NAME, TEST_BUCKET, "copied-object.txt");
        assertNotNull(response);
        assertTrue(minioUtils.isObjectExist(TEST_BUCKET, "copied-object.txt"));
    }

    @Test
    @Order(13)
    @DisplayName("测试removeFile和removeFiles")
    void testRemoveFileAndRemoveFiles() {
        InputStream stream1 = new ByteArrayInputStream("content1".getBytes(StandardCharsets.UTF_8));
        InputStream stream2 = new ByteArrayInputStream("content2".getBytes(StandardCharsets.UTF_8));
        minioUtils.uploadFile(TEST_BUCKET, "delete1.txt", stream1);
        minioUtils.uploadFile(TEST_BUCKET, "delete2.txt", stream2);

        assertTrue(minioUtils.isObjectExist(TEST_BUCKET, "delete1.txt"));
        minioUtils.removeFile(TEST_BUCKET, "delete1.txt");
        assertFalse(minioUtils.isObjectExist(TEST_BUCKET, "delete1.txt"));

        minioUtils.removeFiles(TEST_BUCKET, Arrays.asList("delete2.txt"));
        assertFalse(minioUtils.isObjectExist(TEST_BUCKET, "delete2.txt"));
    }

    @Test
    @Order(14)
    @DisplayName("测试getPresignedObjectUrl带过期时间")
    void testGetPresignedObjectUrlWithExpiry() {
        InputStream stream = new ByteArrayInputStream(CONTENT.getBytes(StandardCharsets.UTF_8));
        minioUtils.uploadFile(TEST_BUCKET, OBJECT_NAME, stream);

        String url = minioUtils.getPresignedObjectUrl(TEST_BUCKET, OBJECT_NAME, 60);
        assertNotNull(url);
        assertTrue(url.contains(OBJECT_NAME));
    }

    @Test
    @Order(15)
    @DisplayName("测试getPresignedObjectUrl不带过期时间")
    void testGetPresignedObjectUrl() {
        InputStream stream = new ByteArrayInputStream(CONTENT.getBytes(StandardCharsets.UTF_8));
        minioUtils.uploadFile(TEST_BUCKET, OBJECT_NAME, stream);

        String url = minioUtils.getPresignedObjectUrl(TEST_BUCKET, OBJECT_NAME);
        assertNotNull(url);
        assertTrue(url.contains(OBJECT_NAME));
    }

    @Test
    @Order(16)
    @DisplayName("测试uploadImage和base64ToInputStream")
    void testUploadImageAndBase64ToInputStream() {
        String base64 = Base64.getEncoder().encodeToString("test image content".getBytes(StandardCharsets.UTF_8));
        ObjectWriteResponse response = minioUtils.uploadImage(TEST_BUCKET, base64, "testimage");
        assertNotNull(response);

        // 测试空base64返回null
        assertNull(minioUtils.uploadImage(TEST_BUCKET, "", "testimage"));
        assertNull(minioUtils.uploadImage(TEST_BUCKET, null, "testimage"));

        // 测试base64ToInputStream
        InputStream stream = MinioUtils.base64ToInputStream(base64);
        assertNotNull(stream);
    }

    @Test
    @Order(17)
    @DisplayName("测试getUtf8ByURLDecoder")
    void testGetUtf8ByURLDecoder() throws UnsupportedEncodingException {
        String original = "Hello 世界";
        String encoded = java.net.URLEncoder.encode(original, "UTF-8");
        String decoded = minioUtils.getUtf8ByURLDecoder(encoded);
        assertEquals(original, decoded);

        // 测试带有不规范%的字符串
        String malformed = "Hello%20World%";
        String result = minioUtils.getUtf8ByURLDecoder(malformed);
        assertNotNull(result);
    }

    @Test
    @Order(18)
    @DisplayName("测试getBucketPolicy")
    void testGetBucketPolicy() {
        String policy = minioUtils.getBucketPolicy(TEST_BUCKET);
        assertNotNull(policy);
    }

    private String inputStreamToString(InputStream stream) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int len;
        while ((len = stream.read(buffer)) != -1) {
            baos.write(buffer, 0, len);
        }
        return new String(baos.toByteArray(), StandardCharsets.UTF_8);
    }
}
