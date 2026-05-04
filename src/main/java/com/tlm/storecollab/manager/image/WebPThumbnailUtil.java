package com.tlm.storecollab.manager.image;

import lombok.extern.slf4j.Slf4j;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

/**
 * 图片转WebP缩略图工具类（开源版）
 * 依赖：com.github.usefulness:webp-imageio:0.10.2
 * 
 * 支持多种输入类型：
 * - String (文件路径)
 * - File
 * - Path
 * - InputStream
 * - BufferedImage (直接处理内存中的图片)
 */
@Slf4j
public class WebPThumbnailUtil {

    private static final int DEFAULT_QUALITY = 85;
    private static final List<String> SUPPORTED_EXTENSIONS = Arrays.asList("jpg", "jpeg", "png", "bmp", "gif");

    /**
     * 尺寸适配模式
     */
    public enum FitMode {
        /** 强制拉伸到指定尺寸（会变形） */
        STRETCH,
        /** 按比例缩放，完全在目标尺寸内（可能留白） */
        CONTAIN,
        /** 按比例缩放，填满指定尺寸并裁剪超出部分 */
        COVER
    }

    // ==================== 基础转换方法（核心） ====================

    /**
     * 核心方法：将BufferedImage转换为WebP缩略图并保存
     * 
     * @param image      源图片
     * @param outputFile 输出文件
     * @param width      目标宽度
     * @param height     目标高度
     * @param quality    图片质量（0-100）
     * @param fitMode    尺寸适配模式
     * @return 是否成功
     */
    public static boolean toWebPThumbnail(BufferedImage image, File outputFile,
                                          int width, int height, int quality,
                                          FitMode fitMode) {
        if (image == null || outputFile == null) {
            System.err.println("❌ 图片或输出文件不能为空");
            return false;
        }

        try {
            // 1. 调整图片尺寸
            BufferedImage thumbnail = resizeImage(image, width, height, fitMode);

            // 2. 确保输出目录存在
            File parentDir = outputFile.getParentFile();
            if (parentDir != null && !parentDir.exists()) {
                parentDir.mkdirs();
            }

            // 3. 先写入内存流，避免 ImageIO.write 直接操作文件句柄导致 Windows 上无法删除临时文件
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            boolean success = ImageIO.write(thumbnail, "webp", baos);
            if (!success) {
                System.err.println("❌ 保存失败，请确保环境支持WebP编码");
                return false;
            }

            // 4. 使用 try-with-resources 写入文件，确保流一定关闭
            try (FileOutputStream fos = new FileOutputStream(outputFile)) {
                baos.writeTo(fos);
                fos.flush();
            }

            System.out.println("✅ WebP缩略图生成成功: " + outputFile.getAbsolutePath());
            return true;

        } catch (IOException e) {
            System.err.println("❌ 转换失败: " + e.getMessage());
            return false;
        }
    }

    // ==================== 接收 String 路径的重载 ====================

    /**
     * 接收字符串路径（完整参数）
     */
    public static boolean toWebPThumbnail(String inputPath, String outputPath, 
                                          int width, int height, int quality, 
                                          FitMode fitMode) {
        File inputFile = new File(inputPath);
        if (!inputFile.exists()) {
            System.err.println("❌ 源文件不存在: " + inputPath);
            return false;
        }
        
        BufferedImage image = readImage(inputFile);
        if (image == null) return false;
        
        return toWebPThumbnail(image, new File(outputPath), width, height, quality, fitMode);
    }

    /**
     * 使用默认质量85和CONTAIN模式
     */
    public static boolean toWebPThumbnail(String inputPath, String outputPath, 
                                          int width, int height) {
        return toWebPThumbnail(inputPath, outputPath, width, height, DEFAULT_QUALITY, FitMode.CONTAIN);
    }

    /**
     * 只指定宽度，高度自动等比例
     */
    public static boolean toWebPThumbnailByWidth(String inputPath, String outputPath,
                                                  int targetWidth, int quality) {
        BufferedImage image = readImage(new File(inputPath));
        if (image == null) return false;

        int targetHeight = (int) ((double) targetWidth / image.getWidth() * image.getHeight());
        return toWebPThumbnail(image, new File(outputPath), targetWidth, targetHeight, quality, FitMode.CONTAIN);
    }

    /**
     * 只指定高度，宽度自动等比例
     */
    public static boolean toWebPThumbnailByHeight(String inputPath, String outputPath,
                                                   int targetHeight, int quality) {
        BufferedImage image = readImage(new File(inputPath));
        if (image == null) return false;

        int targetWidth = (int) ((double) targetHeight / image.getHeight() * image.getWidth());
        return toWebPThumbnail(image, new File(outputPath), targetWidth, targetHeight, quality, FitMode.CONTAIN);
    }

    /**
     * 最大尺寸限制（在原比例下，不超过指定宽高）
     */
    public static boolean toWebPThumbnailMaxSize(String inputPath, String outputPath,
                                                  int maxWidth, int maxHeight, int quality) {
        BufferedImage image = readImage(new File(inputPath));
        if (image == null) return false;

        int originalWidth = image.getWidth();
        int originalHeight = image.getHeight();

        double widthRatio = (double) maxWidth / originalWidth;
        double heightRatio = (double) maxHeight / originalHeight;
        double ratio = Math.min(widthRatio, heightRatio);

        if (ratio >= 1.0) {
            // 原图已经小于限制，直接复制
            return toWebPThumbnail(image, new File(outputPath), originalWidth, originalHeight, quality, FitMode.CONTAIN);
        } else {
            int targetWidth = (int) (originalWidth * ratio);
            int targetHeight = (int) (originalHeight * ratio);
            return toWebPThumbnail(image, new File(outputPath), targetWidth, targetHeight, quality, FitMode.CONTAIN);
        }
    }

    // ==================== 接收 File 类型的重载 ====================

    /**
     * 接收 File 类型（完整参数）
     */
    public static boolean toWebPThumbnail(File inputFile, File outputFile, 
                                          int width, int height, int quality, 
                                          FitMode fitMode) {
        if (!inputFile.exists()) {
            System.err.println("❌ 源文件不存在: " + inputFile.getAbsolutePath());
            return false;
        }
        
        BufferedImage image = readImage(inputFile);
        if (image == null) return false;
        
        return toWebPThumbnail(image, outputFile, width, height, quality, fitMode);
    }

    /**
     * 使用默认参数
     */
    public static boolean toWebPThumbnail(File inputFile, File outputFile, int width, int height) {
        return toWebPThumbnail(inputFile, outputFile, width, height, DEFAULT_QUALITY, FitMode.CONTAIN);
    }

    /**
     * 按宽度等比缩放
     */
    public static boolean toWebPThumbnailByWidth(File inputFile, File outputFile,
                                                  int targetWidth, int quality) {
        BufferedImage image = readImage(inputFile);
        if (image == null) return false;

        int targetHeight = (int) ((double) targetWidth / image.getWidth() * image.getHeight());
        return toWebPThumbnail(image, outputFile, targetWidth, targetHeight, quality, FitMode.CONTAIN);
    }

    /**
     * 按高度等比缩放
     */
    public static boolean toWebPThumbnailByHeight(File inputFile, File outputFile,
                                                   int targetHeight, int quality) {
        BufferedImage image = readImage(inputFile);
        if (image == null) return false;

        int targetWidth = (int) ((double) targetHeight / image.getHeight() * image.getWidth());
        return toWebPThumbnail(image, outputFile, targetWidth, targetHeight, quality, FitMode.CONTAIN);
    }

    // ==================== 接收 Path 类型的重载 ====================

    public static boolean toWebPThumbnail(Path inputPath, Path outputPath, 
                                          int width, int height, int quality, 
                                          FitMode fitMode) {
        return toWebPThumbnail(inputPath.toFile(), outputPath.toFile(), width, height, quality, fitMode);
    }

    public static boolean toWebPThumbnail(Path inputPath, Path outputPath, int width, int height) {
        return toWebPThumbnail(inputPath.toFile(), outputPath.toFile(), width, height, DEFAULT_QUALITY, FitMode.CONTAIN);
    }

    public static boolean toWebPThumbnailByWidth(Path inputPath, Path outputPath, 
                                                  int targetWidth, int quality) {
        return toWebPThumbnailByWidth(inputPath.toFile(), outputPath.toFile(), targetWidth, quality);
    }

    public static boolean toWebPThumbnailByHeight(Path inputPath, Path outputPath, 
                                                   int targetHeight, int quality) {
        return toWebPThumbnailByHeight(inputPath.toFile(), outputPath.toFile(), targetHeight, quality);
    }

    // ==================== 接收 InputStream 的重载 ====================

    /**
     * 从 InputStream 读取并生成缩略图
     */
    public static boolean toWebPThumbnail(InputStream inputStream, File outputFile,
                                          int width, int height, int quality,
                                          FitMode fitMode) {
        if (inputStream == null) {
            return false;
        }

        // 先将 InputStream 内容读取到 byte[]，避免 ImageIO.read(InputStream) 创建未关闭的 ImageInputStream
        byte[] imageBytes;
        try {
            imageBytes = toByteArray(inputStream);
        } catch (IOException e) {
            log.error("读取输入流出错, WebPThumbnailUtil", e);
            return false;
        } finally {
            try {
                inputStream.close();
            } catch (IOException e) {
                // ignore
            }
        }

        try (ByteArrayInputStream bais = new ByteArrayInputStream(imageBytes)) {
            BufferedImage image = ImageIO.read(bais);
            if (image == null) {
                System.err.println("❌ 无法从InputStream读取图片");
                return false;
            }
            return toWebPThumbnail(image, outputFile, width, height, quality, fitMode);
        } catch (IOException e) {
            log.error("处理图片出错, WebPThumbnailUtil", e);
            return false;
        }
    }

    public static boolean toWebPThumbnail(InputStream inputStream, File outputFile, 
                                          int width, int height) {
        return toWebPThumbnail(inputStream, outputFile, width, height, DEFAULT_QUALITY, FitMode.CONTAIN);
    }

    // ==================== 直接接收 BufferedImage 的重载 ====================

    public static boolean toWebPThumbnail(BufferedImage image, File outputFile, 
                                          int width, int height, int quality) {
        return toWebPThumbnail(image, outputFile, width, height, quality, FitMode.CONTAIN);
    }

    public static boolean toWebPThumbnail(BufferedImage image, File outputFile, 
                                          int width, int height) {
        return toWebPThumbnail(image, outputFile, width, height, DEFAULT_QUALITY, FitMode.CONTAIN);
    }

    /**
     * 不调整尺寸，仅格式转换（原图尺寸）
     */
    public static boolean convertToWebP(BufferedImage image, File outputFile, int quality) {
        return toWebPThumbnail(image, outputFile, image.getWidth(), image.getHeight(), quality, FitMode.CONTAIN);
    }

    // ==================== 批量处理方法 ====================

    /**
     * 批量转换目录下所有图片
     */
    public static int batchConvert(File inputDir, File outputDir, 
                                   int width, int height, int quality, 
                                   FitMode fitMode) {
        if (!inputDir.exists() || !inputDir.isDirectory()) {
            System.err.println("❌ 输入目录不存在: " + inputDir);
            return 0;
        }
        
        if (!outputDir.exists()) {
            outputDir.mkdirs();
        }
        
        File[] imageFiles = inputDir.listFiles((dir, name) -> {
            String lowerName = name.toLowerCase();
            for (String ext : SUPPORTED_EXTENSIONS) {
                if (lowerName.endsWith("." + ext)) {
                    return true;
                }
            }
            return false;
        });
        
        if (imageFiles == null || imageFiles.length == 0) {
            System.out.println("⚠️ 目录中没有找到支持的图片文件");
            return 0;
        }
        
        int successCount = 0;
        for (File imageFile : imageFiles) {
            String fileName = imageFile.getName();
            String baseName = fileName.substring(0, fileName.lastIndexOf('.'));
            File outputFile = new File(outputDir, baseName + ".webp");
            
            if (toWebPThumbnail(imageFile, outputFile, width, height, quality, fitMode)) {
                successCount++;
            }
        }
        
        System.out.printf("📊 批量转换完成：成功 %d / 总计 %d%n", successCount, imageFiles.length);
        return successCount;
    }

    /**
     * 批量转换（使用默认参数）
     */
    public static int batchConvert(File inputDir, File outputDir, int width, int height) {
        return batchConvert(inputDir, outputDir, width, height, DEFAULT_QUALITY, FitMode.CONTAIN);
    }

    // ==================== 辅助方法 ====================

    /**
     * 将 InputStream 内容读取为 byte[]
     */
    private static byte[] toByteArray(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int n;
        while ((n = input.read(buffer)) != -1) {
            output.write(buffer, 0, n);
        }
        return output.toByteArray();
    }

    /**
     * 读取图片，支持多种格式
     */
    private static BufferedImage readImage(File file) {
        try {
            BufferedImage image = ImageIO.read(file);
            if (image == null) {
                System.err.println("❌ 无法读取图片格式: " + file.getName());
            }
            return image;
        } catch (IOException e) {
            System.err.println("❌ 读取图片失败: " + e.getMessage());
            return null;
        }
    }

    /**
     * 调整图片尺寸，支持三种模式
     */
    private static BufferedImage resizeImage(BufferedImage original, int targetWidth, 
                                              int targetHeight, FitMode mode) {
        int originalWidth = original.getWidth();
        int originalHeight = original.getHeight();
        
        switch (mode) {
            case STRETCH:
                // 直接拉伸
                BufferedImage stretched = new BufferedImage(targetWidth, targetHeight, original.getType());
                Graphics2D gStretch = stretched.createGraphics();
                gStretch.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                gStretch.drawImage(original, 0, 0, targetWidth, targetHeight, null);
                gStretch.dispose();
                return stretched;
                
            case CONTAIN:
                // 等比缩放，居中留白
                double ratioContain = Math.min((double) targetWidth / originalWidth, (double) targetHeight / originalHeight);
                int scaledWidth = (int) (originalWidth * ratioContain);
                int scaledHeight = (int) (originalHeight * ratioContain);
                
                BufferedImage container = new BufferedImage(targetWidth, targetHeight, original.getType());
                Graphics2D gContain = container.createGraphics();
                gContain.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                gContain.setBackground(new Color(0, 0, 0, 0));
                gContain.clearRect(0, 0, targetWidth, targetHeight);
                
                int x = (targetWidth - scaledWidth) / 2;
                int y = (targetHeight - scaledHeight) / 2;
                gContain.drawImage(original, x, y, scaledWidth, scaledHeight, null);
                gContain.dispose();
                return container;
                
            case COVER:
                // 等比缩放并裁剪中心区域
                double ratioCover = Math.max((double) targetWidth / originalWidth, (double) targetHeight / originalHeight);
                int coverScaledWidth = (int) (originalWidth * ratioCover);
                int coverScaledHeight = (int) (originalHeight * ratioCover);
                
                BufferedImage tempImage = new BufferedImage(coverScaledWidth, coverScaledHeight, original.getType());
                Graphics2D gTemp = tempImage.createGraphics();
                gTemp.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                gTemp.drawImage(original, 0, 0, coverScaledWidth, coverScaledHeight, null);
                gTemp.dispose();
                
                // 裁剪中心区域
                int cropX = (coverScaledWidth - targetWidth) / 2;
                int cropY = (coverScaledHeight - targetHeight) / 2;
                return tempImage.getSubimage(Math.max(0, cropX), Math.max(0, cropY), targetWidth, targetHeight);
                
            default:
                return original;
        }
    }
}