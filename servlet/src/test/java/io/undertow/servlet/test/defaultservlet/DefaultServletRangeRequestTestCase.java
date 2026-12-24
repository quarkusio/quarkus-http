/*
 * JBoss, Home of Professional Open Source.
 * Copyright 2014 Red Hat, Inc., and individual contributors
 * as indicated by the @author tags.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */

package io.undertow.servlet.test.defaultservlet;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import jakarta.servlet.ServletException;

import org.apache.http.HttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.util.EntityUtils;
import org.junit.AfterClass;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import io.undertow.server.handlers.PathHandler;
import io.undertow.server.handlers.resource.ClassPathResourceManager;
import io.undertow.servlet.api.DeploymentInfo;
import io.undertow.servlet.api.DeploymentManager;
import io.undertow.servlet.api.ServletContainer;
import io.undertow.servlet.api.ServletInfo;
import io.undertow.servlet.handlers.DefaultServlet;
import io.undertow.servlet.test.util.TestClassIntrospector;
import io.undertow.testutils.DefaultServer;
import io.undertow.testutils.TestHttpClient;
import io.undertow.httpcore.HttpHeaderNames;
import io.undertow.httpcore.StatusCodes;

/**
 * Range requests against the default servlet backed by a {@link ClassPathResourceManager},
 * which serves content through {@link io.undertow.server.handlers.resource.URLResource}.
 * The file must be much larger than the server buffer so that the requested range spans
 * several read chunks.
 */
@RunWith(DefaultServer.class)
public class DefaultServletRangeRequestTestCase {

    private static final int FILE_SIZE = 200_000;

    private static byte[] content;
    private static Path tempDir;

    @BeforeClass
    public static void setup() throws ServletException, IOException {
        tempDir = Files.createTempDirectory("default-servlet-range-test");
        content = new byte[FILE_SIZE];
        for (int i = 0; i < content.length; i++) {
            content[i] = (byte) ('a' + (i % 26));
        }
        Files.write(tempDir.resolve("big.txt"), content);

        final PathHandler root = new PathHandler();
        final ServletContainer container = ServletContainer.Factory.newInstance();

        URLClassLoader resourceClassLoader = new URLClassLoader(new URL[] { tempDir.toUri().toURL() }, null);
        DeploymentInfo builder = new DeploymentInfo()
                .setClassIntrospecter(TestClassIntrospector.INSTANCE)
                .setClassLoader(DefaultServletRangeRequestTestCase.class.getClassLoader())
                .setContextPath("/servletContext")
                .setDeploymentName("servletContext.war")
                .setResourceManager(new ClassPathResourceManager(resourceClassLoader));

        builder.addServlet(new ServletInfo("default", DefaultServlet.class)
                .addMapping("/*"));

        DeploymentManager manager = container.addDeployment(builder);
        manager.deploy();
        root.addPrefixPath(builder.getContextPath(), manager.start());

        DefaultServer.setRootHandler(root);
    }

    @AfterClass
    public static void cleanup() throws IOException {
        if (tempDir != null) {
            Files.deleteIfExists(tempDir.resolve("big.txt"));
            Files.deleteIfExists(tempDir);
        }
    }

    @Test
    public void testRangeRequestStartNotChunkAligned() throws IOException {
        TestHttpClient client = new TestHttpClient();
        try {
            int start = 100_000;
            HttpGet get = new HttpGet(DefaultServer.getDefaultServerURL() + "/servletContext/big.txt");
            get.addHeader(HttpHeaderNames.RANGE, "bytes=" + start + "-");
            HttpResponse result = client.execute(get);
            Assert.assertEquals(StatusCodes.PARTIAL_CONTENT, result.getStatusLine().getStatusCode());
            byte[] body = EntityUtils.toByteArray(result.getEntity());
            Assert.assertEquals(FILE_SIZE - start, body.length);
            Assert.assertArrayEquals(Arrays.copyOfRange(content, start, FILE_SIZE), body);
        } finally {
            client.getConnectionManager().shutdown();
        }
    }

    @Test
    public void testRangeRequestWithExplicitEnd() throws IOException {
        TestHttpClient client = new TestHttpClient();
        try {
            int start = 50_001;
            int end = 150_002;
            HttpGet get = new HttpGet(DefaultServer.getDefaultServerURL() + "/servletContext/big.txt");
            get.addHeader(HttpHeaderNames.RANGE, "bytes=" + start + "-" + end);
            HttpResponse result = client.execute(get);
            Assert.assertEquals(StatusCodes.PARTIAL_CONTENT, result.getStatusLine().getStatusCode());
            byte[] body = EntityUtils.toByteArray(result.getEntity());
            Assert.assertEquals(end - start + 1, body.length);
            Assert.assertArrayEquals(Arrays.copyOfRange(content, start, end + 1), body);
        } finally {
            client.getConnectionManager().shutdown();
        }
    }
}
