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
import com.vertexvis.model.CreateCopyDestinationJobRequest;
import com.vertexvis.model.CreateCopyDestinationJobRequestData;
import com.vertexvis.model.CreateCopyDestinationJobRequestDataAttributes;
import com.vertexvis.model.CreateSceneCopyDestinationJob;
import com.vertexvis.model.SceneCopyDestinationJob;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.OffsetDateTime;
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
