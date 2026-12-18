package com.vertexvis.api;

import com.vertexvis.ApiClient;
import com.vertexvis.ApiException;
import com.vertexvis.ApiResponse;
import com.vertexvis.auth.OAuth;
import com.vertexvis.model.ApiError;
import com.vertexvis.model.CopyDestinationJob;
import com.vertexvis.model.CopyDestinationJobData;
import com.vertexvis.model.CopyDestinationJobDataAttributes;
import com.vertexvis.model.CopyDestinationJobList;
import com.vertexvis.model.CopyPresignedUrlData;
import com.vertexvis.model.CopyPresignedUrlList;
import com.vertexvis.model.CopySourceJob;
import com.vertexvis.model.CopySourceJobData;
import com.vertexvis.model.CopySourceJobDataAttributes;
import com.vertexvis.model.CreateCopyDestinationJobRequest;
import com.vertexvis.model.CreateCopyDestinationJobRequestData;
import com.vertexvis.model.CreateCopyDestinationJobRequestDataAttributes;
import com.vertexvis.model.CreateCopyDestinationJobUploadUrlsRequest;
import com.vertexvis.model.CreateCopyDestinationJobUploadUrlsRequestData;
import com.vertexvis.model.CreateCopyDestinationJobUploadUrlsRequestDataAttributes;
import com.vertexvis.model.CreateCopyDestinationJobUploadUrlsRequestDataAttributesFiles;
import com.vertexvis.model.CreateSceneCopyDestinationJob;
import com.vertexvis.model.SceneCopyDestinationJob;
import com.vertexvis.model.SceneCopySourceJob;
import com.vertexvis.model.SceneCopySourceJobResult;
import com.vertexvis.model.UpdateCopyDestinationJobRequest;
import com.vertexvis.model.UpdateCopyDestinationJobRequestData;
import com.vertexvis.model.UpdateCopyDestinationJobRequestDataAttributes;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CopyDestinationJobsTest {

    @Test
    public void createCopyDestinationJobSupportsPerCallBasePathAndDirectBearerToken() throws ApiException, IOException, InterruptedException {
        OkHttpClient sharedHttpClient = new OkHttpClient();
        UUID sourceJobId = UUID.randomUUID();
        UUID destJobIdA = UUID.randomUUID();
        UUID destJobIdB = UUID.randomUUID();

        try (MockWebServer destinationA = new MockWebServer();
             MockWebServer destinationB = new MockWebServer()) {
            destinationA.start();
            destinationB.start();

            String baseUrlA = destinationA.url("").toString().replaceAll("/$", "");
            String baseUrlB = destinationB.url("").toString().replaceAll("/$", "");

            destinationA.enqueue(new MockResponse()
                .setResponseCode(202)
                .addHeader("Content-Type", "application/vnd.api+json")
                .addHeader("content-location", baseUrlA + "/copy-destination-jobs/" + destJobIdA)
                .setBody(queuedJobJson(destJobIdA, sourceJobId, baseUrlA)));

            destinationB.enqueue(new MockResponse()
                .setResponseCode(202)
                .addHeader("Content-Type", "application/vnd.api+json")
                .addHeader("content-location", baseUrlB + "/copy-destination-jobs/" + destJobIdB)
                .setBody(queuedJobJson(destJobIdB, sourceJobId, baseUrlB)));

            CreateCopyDestinationJobRequest request = new CreateCopyDestinationJobRequest()
                .data(new CreateCopyDestinationJobRequestData()
                    .type(CreateCopyDestinationJobRequestData.TypeEnum.COPY_DESTINATION_JOB)
                    .attributes(new CreateCopyDestinationJobRequestDataAttributes()
                        .sourceJobId(sourceJobId)
                        .job(new CreateSceneCopyDestinationJob()
                            .type(CreateSceneCopyDestinationJob.TypeEnum.SCENE))));

            ApiClient clientA = new ApiClient(sharedHttpClient).setBasePath(baseUrlA);
            clientA.setAccessToken("direct-token-a");
            ApiResponse<CopyDestinationJob> responseA = new CopyDataApi(clientA).createCopyDestinationJobWithHttpInfo(request);

            ApiClient clientB = new ApiClient(sharedHttpClient).setBasePath(baseUrlB);
            ((OAuth) clientB.getAuthentication("OAuth2")).setAccessToken("direct-token-b");
            ApiResponse<CopyDestinationJob> responseB = new CopyDataApi(clientB).createCopyDestinationJobWithHttpInfo(request);

            assertEquals(202, responseA.getStatusCode());
            assertEquals(destJobIdA, responseA.getData().getData().getId());
            assertEquals(CopyDestinationJobData.TypeEnum.COPY_DESTINATION_JOB, responseA.getData().getData().getType());
            assertEquals(CopyDestinationJobDataAttributes.StatusEnum.QUEUED, responseA.getData().getData().getAttributes().getStatus());
            assertEquals(sourceJobId, responseA.getData().getData().getAttributes().getSourceJobId());
            assertEquals(SceneCopyDestinationJob.TypeEnum.SCENE, responseA.getData().getData().getAttributes().getJob().getType());
            assertNull(responseA.getData().getData().getAttributes().getJob().getSceneId());
            assertNull(responseA.getData().getData().getAttributes().getCompletedAt());

            assertEquals(202, responseB.getStatusCode());
            assertEquals(destJobIdB, responseB.getData().getData().getId());

            RecordedRequest recordedA = destinationA.takeRequest();
            assertEquals("POST", recordedA.getMethod());
            assertEquals("/copy-destination-jobs", recordedA.getPath());
            assertEquals("Bearer direct-token-a", recordedA.getHeader("Authorization"));
            assertTrue(recordedA.getHeader("Content-Type").startsWith("application/vnd.api+json"));
            String bodyA = recordedA.getBody().readUtf8();
            assertTrue(bodyA.contains(sourceJobId.toString()));
            assertTrue(bodyA.contains("\"type\":\"scene\""));
            assertEquals(1, destinationA.getRequestCount());

            RecordedRequest recordedB = destinationB.takeRequest();
            assertEquals("POST", recordedB.getMethod());
            assertEquals("/copy-destination-jobs", recordedB.getPath());
            assertEquals("Bearer direct-token-b", recordedB.getHeader("Authorization"));
            assertEquals(1, destinationB.getRequestCount());
        }
    }

    @Test
    public void getAndListCopyDestinationJobsDeserializeSucceededAndFailedPayloads() throws ApiException, IOException, InterruptedException {
        UUID sourceJobId = UUID.randomUUID();
        UUID succeededJobId = UUID.randomUUID();
        UUID failedJobId = UUID.randomUUID();
        UUID sceneId = UUID.randomUUID();

        try (MockWebServer server = new MockWebServer()) {
            server.start();
            String baseUrl = server.url("").toString().replaceAll("/$", "");

            server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/vnd.api+json")
                .setBody("{"
                    + "\"data\":{"
                    + "\"id\":\"" + succeededJobId + "\","
                    + "\"type\":\"copy-destination-job\","
                    + "\"attributes\":{"
                    + "\"status\":\"succeeded\","
                    + "\"sourceJobId\":\"" + sourceJobId + "\","
                    + "\"job\":{\"type\":\"scene\",\"sceneId\":\"" + sceneId + "\"},"
                    + "\"createdAt\":\"2026-12-15T18:00:00Z\","
                    + "\"completedAt\":\"2026-12-15T18:05:00Z\""
                    + "},"
                    + "\"links\":{\"self\":{\"href\":\"" + baseUrl + "/copy-destination-jobs/" + succeededJobId + "\"}}"
                    + "}"
                    + "}"));

            server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/vnd.api+json")
                .setBody("{"
                    + "\"data\":{"
                    + "\"id\":\"" + failedJobId + "\","
                    + "\"type\":\"copy-destination-job\","
                    + "\"attributes\":{"
                    + "\"status\":\"failed\","
                    + "\"sourceJobId\":\"" + sourceJobId + "\","
                    + "\"job\":{\"type\":\"scene\"},"
                    + "\"createdAt\":\"2026-12-15T18:00:00Z\","
                    + "\"completedAt\":\"2026-12-15T18:06:00Z\","
                    + "\"errors\":[{\"status\":\"504\",\"code\":\"DeadlineExceeded\",\"title\":\"Copy failed.\",\"detail\":\"Timed out.\"}]"
                    + "},"
                    + "\"links\":{\"self\":{\"href\":\"" + baseUrl + "/copy-destination-jobs/" + failedJobId + "\"}}"
                    + "}"
                    + "}"));

            server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/vnd.api+json")
                .setBody("{"
                    + "\"data\":[{"
                    + "\"id\":\"" + succeededJobId + "\","
                    + "\"type\":\"copy-destination-job\","
                    + "\"attributes\":{"
                    + "\"status\":\"succeeded\","
                    + "\"sourceJobId\":\"" + sourceJobId + "\","
                    + "\"job\":{\"type\":\"scene\",\"sceneId\":\"" + sceneId + "\"},"
                    + "\"createdAt\":\"2026-12-15T18:00:00Z\","
                    + "\"completedAt\":\"2026-12-15T18:05:00Z\""
                    + "},"
                    + "\"links\":{\"self\":{\"href\":\"" + baseUrl + "/copy-destination-jobs/" + succeededJobId + "\"}}"
                    + "}],"
                    + "\"links\":{\"self\":{\"href\":\"" + baseUrl + "/copy-destination-jobs\"}}"
                    + "}"));

            ApiClient client = new ApiClient().setBasePath(baseUrl);
            client.setAccessToken("read-token");
            CopyDataApi api = new CopyDataApi(client);

            CopyDestinationJob succeeded = api.getCopyDestinationJob(succeededJobId);
            assertEquals(CopyDestinationJobDataAttributes.StatusEnum.SUCCEEDED, succeeded.getData().getAttributes().getStatus());
            assertEquals(sceneId, succeeded.getData().getAttributes().getJob().getSceneId());
            assertEquals(OffsetDateTime.parse("2026-12-15T18:05:00Z"), succeeded.getData().getAttributes().getCompletedAt());

            CopyDestinationJob failed = api.getCopyDestinationJob(failedJobId);
            assertEquals(CopyDestinationJobDataAttributes.StatusEnum.FAILED, failed.getData().getAttributes().getStatus());
            assertNotNull(failed.getData().getAttributes().getErrors());
            assertEquals(1, failed.getData().getAttributes().getErrors().size());
            ApiError error = failed.getData().getAttributes().getErrors().iterator().next();
            assertEquals("Copy failed.", error.getTitle());

            CopyDestinationJobList list = api.getCopyDestinationJobs("cursor-1", 10);
            assertEquals(1, list.getData().size());
            assertEquals(succeededJobId, list.getData().get(0).getId());

            RecordedRequest getReq1 = server.takeRequest();
            assertEquals("GET", getReq1.getMethod());
            assertEquals("/copy-destination-jobs/" + succeededJobId, getReq1.getPath());
            assertEquals("Bearer read-token", getReq1.getHeader("Authorization"));

            RecordedRequest getReq2 = server.takeRequest();
            assertEquals("GET", getReq2.getMethod());
            assertEquals("/copy-destination-jobs/" + failedJobId, getReq2.getPath());

            RecordedRequest listReq = server.takeRequest();
            assertEquals("GET", listReq.getMethod());
            assertTrue(listReq.getPath().startsWith("/copy-destination-jobs?"));
            assertTrue(listReq.getPath().contains("page%5Bcursor%5D=cursor-1") || listReq.getPath().contains("page[cursor]=cursor-1"));
            assertTrue(listReq.getPath().contains("page%5Bsize%5D=10") || listReq.getPath().contains("page[size]=10"));
            assertEquals("Bearer read-token", listReq.getHeader("Authorization"));
        }
    }

    @Test
    public void createCopyDestinationJobUploadUrlsSerializesRequestAndDeserializesCopyPresignedUrlList() throws ApiException, IOException, InterruptedException {
        UUID destJobId = UUID.randomUUID();
        UUID urlId1 = UUID.randomUUID();
        UUID urlId2 = UUID.randomUUID();

        try (MockWebServer server = new MockWebServer()) {
            server.start();
            String baseUrl = server.url("").toString().replaceAll("/$", "");

            server.enqueue(new MockResponse()
                .setResponseCode(201)
                .addHeader("Content-Type", "application/vnd.api+json")
                .addHeader("location", baseUrl + "/copy-destination-jobs/" + destJobId + "/upload-urls")
                .setBody("{"
                    + "\"data\":["
                    + "{"
                    + "\"id\":\"" + urlId1 + "\","
                    + "\"type\":\"presigned-url\","
                    + "\"attributes\":{"
                    + "\"uri\":\"https://s3.example.com/bucket/scene/scene.pb?sig=1\","
                    + "\"path\":\"scene/scene.pb\","
                    + "\"expiresAt\":\"2026-12-18T16:00:00Z\","
                    + "\"headers\":{\"Content-Type\":\"application/octet-stream\",\"x-amz-checksum-sha256\":\"abc123\"}"
                    + "}"
                    + "},"
                    + "{"
                    + "\"id\":\"" + urlId2 + "\","
                    + "\"type\":\"presigned-url\","
                    + "\"attributes\":{"
                    + "\"uri\":\"https://s3.example.com/bucket/scene/geometry.bin?sig=2\","
                    + "\"path\":\"scene/geometry.bin\""
                    + "}"
                    + "}"
                    + "]"
                    + "}"));

            CreateCopyDestinationJobUploadUrlsRequest request = new CreateCopyDestinationJobUploadUrlsRequest()
                .data(new CreateCopyDestinationJobUploadUrlsRequestData()
                    .type(CreateCopyDestinationJobUploadUrlsRequestData.TypeEnum.UPLOAD_URL)
                    .attributes(new CreateCopyDestinationJobUploadUrlsRequestDataAttributes()
                        .files(Arrays.asList(
                            new CreateCopyDestinationJobUploadUrlsRequestDataAttributesFiles().path("scene/scene.pb"),
                            new CreateCopyDestinationJobUploadUrlsRequestDataAttributesFiles().path("scene/geometry.bin")
                        ))));

            ApiClient client = new ApiClient().setBasePath(baseUrl);
            client.setAccessToken("upload-token");
            ApiResponse<CopyPresignedUrlList> response = new CopyDataApi(client)
                .createCopyDestinationJobUploadUrlsWithHttpInfo(destJobId, request);

            assertEquals(201, response.getStatusCode());
            assertEquals(2, response.getData().getData().size());

            CopyPresignedUrlData first = response.getData().getData().get(0);
            assertEquals(urlId1, first.getId());
            assertEquals("presigned-url", first.getType());
            assertEquals("https://s3.example.com/bucket/scene/scene.pb?sig=1", first.getAttributes().getUri());
            assertEquals("scene/scene.pb", first.getAttributes().getPath());
            assertEquals(OffsetDateTime.parse("2026-12-18T16:00:00Z"), first.getAttributes().getExpiresAt());
            Map<String, String> headers = first.getAttributes().getHeaders();
            assertNotNull(headers);
            assertEquals("application/octet-stream", headers.get("Content-Type"));
            assertEquals("abc123", headers.get("x-amz-checksum-sha256"));

            CopyPresignedUrlData second = response.getData().getData().get(1);
            assertEquals(urlId2, second.getId());
            assertEquals("scene/geometry.bin", second.getAttributes().getPath());
            assertNull(second.getAttributes().getExpiresAt());
            assertTrue(second.getAttributes().getHeaders() == null || second.getAttributes().getHeaders().isEmpty());

            RecordedRequest recorded = server.takeRequest();
            assertEquals("POST", recorded.getMethod());
            assertEquals("/copy-destination-jobs/" + destJobId + "/upload-urls", recorded.getPath());
            assertEquals("Bearer upload-token", recorded.getHeader("Authorization"));
            assertTrue(recorded.getHeader("Content-Type").startsWith("application/vnd.api+json"));
            String body = recorded.getBody().readUtf8();
            assertTrue(body.contains("\"type\":\"upload-url\""));
            assertTrue(body.contains("\"path\":\"scene/scene.pb\""));
            assertTrue(body.contains("\"path\":\"scene/geometry.bin\""));
        }
    }

    @Test
    public void updateCopyDestinationJobPatchesStageAndDeserializesStageEnum() throws ApiException, IOException, InterruptedException {
        UUID sourceJobId = UUID.randomUUID();
        UUID destJobId = UUID.randomUUID();

        try (MockWebServer server = new MockWebServer()) {
            server.start();
            String baseUrl = server.url("").toString().replaceAll("/$", "");

            server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/vnd.api+json")
                .setBody(jobWithStageJson(destJobId, sourceJobId, baseUrl, "running", "uploaded")));

            server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/vnd.api+json")
                .setBody(jobWithStageJson(destJobId, sourceJobId, baseUrl, "running", "receiving")));

            server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/vnd.api+json")
                .setBody(jobWithStageJson(destJobId, sourceJobId, baseUrl, "running", "importing")));

            server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/vnd.api+json")
                .setBody(queuedJobJson(destJobId, sourceJobId, baseUrl)));

            UpdateCopyDestinationJobRequest request = new UpdateCopyDestinationJobRequest()
                .data(new UpdateCopyDestinationJobRequestData()
                    .type(UpdateCopyDestinationJobRequestData.TypeEnum.COPY_DESTINATION_JOB)
                    .attributes(new UpdateCopyDestinationJobRequestDataAttributes()
                        .stage(UpdateCopyDestinationJobRequestDataAttributes.StageEnum.UPLOADED)));

            ApiClient client = new ApiClient().setBasePath(baseUrl);
            client.setAccessToken("patch-token");
            CopyDataApi api = new CopyDataApi(client);

            ApiResponse<CopyDestinationJob> patched = api.updateCopyDestinationJobWithHttpInfo(destJobId, request);
            assertEquals(200, patched.getStatusCode());
            assertEquals(CopyDestinationJobDataAttributes.StatusEnum.RUNNING, patched.getData().getData().getAttributes().getStatus());
            assertEquals(CopyDestinationJobDataAttributes.StageEnum.UPLOADED, patched.getData().getData().getAttributes().getStage());

            CopyDestinationJob receiving = api.getCopyDestinationJob(destJobId);
            assertEquals(CopyDestinationJobDataAttributes.StageEnum.RECEIVING, receiving.getData().getAttributes().getStage());

            CopyDestinationJob importing = api.getCopyDestinationJob(destJobId);
            assertEquals(CopyDestinationJobDataAttributes.StageEnum.IMPORTING, importing.getData().getAttributes().getStage());

            CopyDestinationJob withoutStage = api.getCopyDestinationJob(destJobId);
            assertNull(withoutStage.getData().getAttributes().getStage());

            RecordedRequest patchReq = server.takeRequest();
            assertEquals("PATCH", patchReq.getMethod());
            assertEquals("/copy-destination-jobs/" + destJobId, patchReq.getPath());
            assertEquals("Bearer patch-token", patchReq.getHeader("Authorization"));
            assertTrue(patchReq.getHeader("Content-Type").startsWith("application/vnd.api+json"));
            String patchBody = patchReq.getBody().readUtf8();
            assertTrue(patchBody.contains("\"type\":\"copy-destination-job\""));
            assertTrue(patchBody.contains("\"stage\":\"uploaded\""));
        }
    }

    @Test
    public void getCopySourceJobDeserializesResultWhenSucceededAndOmitsResultOtherwise() throws ApiException, IOException, InterruptedException {
        UUID succeededJobId = UUID.randomUUID();
        UUID runningJobId = UUID.randomUUID();
        UUID sourceSceneId = UUID.randomUUID();
        UUID copyDestinationId = UUID.randomUUID();
        UUID destinationSceneId = UUID.randomUUID();

        try (MockWebServer server = new MockWebServer()) {
            server.start();
            String baseUrl = server.url("").toString().replaceAll("/$", "");

            server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/vnd.api+json")
                .setBody("{"
                    + "\"data\":{"
                    + "\"id\":\"" + succeededJobId + "\","
                    + "\"type\":\"copy-source-job\","
                    + "\"attributes\":{"
                    + "\"status\":\"succeeded\","
                    + "\"job\":{\"type\":\"scene\",\"sceneId\":\"" + sourceSceneId + "\",\"copyDestinationId\":\"" + copyDestinationId + "\"},"
                    + "\"result\":{\"type\":\"scene\",\"sceneId\":\"" + destinationSceneId + "\"},"
                    + "\"createdAt\":\"2026-12-18T14:00:00Z\","
                    + "\"completedAt\":\"2026-12-18T14:05:00Z\""
                    + "},"
                    + "\"links\":{\"self\":{\"href\":\"" + baseUrl + "/copy-source-jobs/" + succeededJobId + "\"}}"
                    + "}"
                    + "}"));

            server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/vnd.api+json")
                .setBody("{"
                    + "\"data\":{"
                    + "\"id\":\"" + runningJobId + "\","
                    + "\"type\":\"copy-source-job\","
                    + "\"attributes\":{"
                    + "\"status\":\"running\","
                    + "\"job\":{\"type\":\"scene\",\"sceneId\":\"" + sourceSceneId + "\",\"copyDestinationId\":\"" + copyDestinationId + "\"},"
                    + "\"createdAt\":\"2026-12-18T14:00:00Z\""
                    + "},"
                    + "\"links\":{\"self\":{\"href\":\"" + baseUrl + "/copy-source-jobs/" + runningJobId + "\"}}"
                    + "}"
                    + "}"));

            ApiClient client = new ApiClient().setBasePath(baseUrl);
            client.setAccessToken("source-read-token");
            CopyDataApi api = new CopyDataApi(client);

            CopySourceJob succeeded = api.getCopySourceJob(succeededJobId);
            assertEquals(CopySourceJobData.TypeEnum.COPY_SOURCE_JOB, succeeded.getData().getType());
            assertEquals(CopySourceJobDataAttributes.StatusEnum.SUCCEEDED, succeeded.getData().getAttributes().getStatus());
            assertEquals(SceneCopySourceJob.TypeEnum.SCENE, succeeded.getData().getAttributes().getJob().getType());
            assertEquals(sourceSceneId, succeeded.getData().getAttributes().getJob().getSceneId());
            SceneCopySourceJobResult result = succeeded.getData().getAttributes().getResult();
            assertNotNull(result);
            assertEquals(SceneCopySourceJobResult.TypeEnum.SCENE, result.getType());
            assertEquals(destinationSceneId, result.getSceneId());

            CopySourceJob running = api.getCopySourceJob(runningJobId);
            assertEquals(CopySourceJobDataAttributes.StatusEnum.RUNNING, running.getData().getAttributes().getStatus());
            assertNull(running.getData().getAttributes().getResult());

            RecordedRequest req1 = server.takeRequest();
            assertEquals("GET", req1.getMethod());
            assertEquals("/copy-source-jobs/" + succeededJobId, req1.getPath());
            assertEquals("Bearer source-read-token", req1.getHeader("Authorization"));

            RecordedRequest req2 = server.takeRequest();
            assertEquals("GET", req2.getMethod());
            assertEquals("/copy-source-jobs/" + runningJobId, req2.getPath());
        }
    }

    private static String jobWithStageJson(UUID jobId, UUID sourceJobId, String baseUrl, String status, String stage) {
        return "{"
            + "\"data\":{"
            + "\"id\":\"" + jobId + "\","
            + "\"type\":\"copy-destination-job\","
            + "\"attributes\":{"
            + "\"status\":\"" + status + "\","
            + "\"stage\":\"" + stage + "\","
            + "\"sourceJobId\":\"" + sourceJobId + "\","
            + "\"job\":{\"type\":\"scene\"},"
            + "\"createdAt\":\"2026-12-18T14:00:00Z\""
            + "},"
            + "\"links\":{\"self\":{\"href\":\"" + baseUrl + "/copy-destination-jobs/" + jobId + "\"}}"
            + "}"
            + "}";
    }

    private static String queuedJobJson(UUID jobId, UUID sourceJobId, String baseUrl) {
        return "{"
            + "\"data\":{"
            + "\"id\":\"" + jobId + "\","
            + "\"type\":\"copy-destination-job\","
            + "\"attributes\":{"
            + "\"status\":\"queued\","
            + "\"sourceJobId\":\"" + sourceJobId + "\","
            + "\"job\":{\"type\":\"scene\"},"
            + "\"createdAt\":\"2026-12-15T18:00:00Z\""
            + "},"
            + "\"links\":{\"self\":{\"href\":\"" + baseUrl + "/copy-destination-jobs/" + jobId + "\"}}"
            + "}"
            + "}";
    }
}
