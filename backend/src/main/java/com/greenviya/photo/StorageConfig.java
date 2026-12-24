package com.greenviya.photo;

import com.greenviya.common.AppProperties;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StorageConfig {
    @Bean
    FileStorage fileStorage(AppProperties props, @Value("${S3_BUCKET:}") String bucket, @Value("${S3_REGION:us-east-1}") String region,
            @Value("${S3_ENDPOINT:}") String endpoint, @Value("${FILE_ENCRYPTION_KEY:}") String key,
            @Value("${CLAMAV_HOST:}") String clamHost, @Value("${CLAMAV_PORT:3310}") int clamPort) {
        FileStorage storage = bucket.isBlank() ? new LocalFileStorage(props) : new S3FileStorage(bucket, region, endpoint);
        if (!key.isBlank()) storage = new EncryptedStorage(storage, Base64.getDecoder().decode(key.trim()));
        if (!clamHost.isBlank()) storage = new ScannedStorage(storage, clamHost, clamPort);
        return storage;
    }
}
