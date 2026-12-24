/*
 * JBoss, Home of Professional Open Source.
 * Copyright 2012 Red Hat, Inc., and individual contributors
 * as indicated by the @author tags.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.undertow.servlet.test.response;

import static org.junit.Assert.assertEquals;

import java.io.IOException;

import jakarta.servlet.ServletException;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.apache.http.client.methods.HttpGet;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import io.undertow.servlet.Servlets;
import io.undertow.servlet.handlers.ServletRequestContext;
import io.undertow.servlet.spec.ServletOutputStreamImpl;
import io.undertow.servlet.test.util.DeploymentUtils;
import io.undertow.testutils.DefaultServer;
import io.undertow.testutils.HttpClientUtils;
import io.undertow.testutils.TestHttpClient;

@RunWith(DefaultServer.class)
public class BufferSizeTestCase {

    private static final int BUFFER_SIZE = 1024 * 1024;
    private static final String NOT_COMMITTED = "not committed";
    private static final String DEFAULT_SIZE_BODY = "default buffer size";

    public static class BufferSizeServlet extends HttpServlet {
        @Override
        protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
            response.setBufferSize(BUFFER_SIZE);
            response.getOutputStream().write(new byte[BUFFER_SIZE / 2]);

            if (!response.isCommitted()) {
                response.resetBuffer();
                response.getOutputStream().print(NOT_COMMITTED);
            }
        }
    }

    public static class NullBufferSizeServlet extends HttpServlet {
        @Override
        protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
            try (ServletOutputStream output = new ServletOutputStreamImpl(ServletRequestContext.requireCurrent().getExchange(), null)) {
                output.print(DEFAULT_SIZE_BODY);
            }
        }
    }

    @BeforeClass
    public static void setup() throws ServletException {
        DeploymentUtils.setupServlet(
                Servlets.servlet("buffer", BufferSizeServlet.class).addMapping("/buffer"),
                Servlets.servlet("nullBuffer", NullBufferSizeServlet.class).addMapping("/nullBuffer"));
    }

    @Test
    public void responseIsNotCommittedBeforeBufferIsFull() throws IOException {
        assertResponse("/buffer", NOT_COMMITTED);
    }

    @Test
    public void nullBufferSizeFallsBackToDefault() throws IOException {
        assertResponse("/nullBuffer", DEFAULT_SIZE_BODY);
    }

    private static void assertResponse(String path, String expected) throws IOException {
        TestHttpClient client = new TestHttpClient();
        try {
            HttpGet get = new HttpGet(DefaultServer.getDefaultServerURL() + "/servletContext" + path);
            assertEquals(expected, HttpClientUtils.readResponse(client.execute(get)));
        } finally {
            client.getConnectionManager().shutdown();
        }
    }
}
