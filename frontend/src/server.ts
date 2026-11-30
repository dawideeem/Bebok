import {
  AngularNodeAppEngine,
  createNodeRequestHandler,
  isMainModule,
  writeResponseToNodeResponse,
} from '@angular/ssr/node';
import express from 'express';
import {
  createServer,
  request as httpRequest,
  type IncomingMessage,
  type RequestOptions,
} from 'node:http';
import { request as httpsRequest } from 'node:https';
import { basename, join } from 'node:path';
import type { Writable } from 'node:stream';

const browserDistFolder = join(import.meta.dirname, '../browser');
const backendOriginValue = process.env['BACKEND_ORIGIN'];
const backendOrigin = backendOriginValue ? new URL(backendOriginValue) : null;

if (backendOrigin && !['http:', 'https:'].includes(backendOrigin.protocol)) {
  throw new Error('BACKEND_ORIGIN must use HTTP or HTTPS.');
}

const app = express();
const angularApp = new AngularNodeAppEngine();

function requestBackend(
  url: URL,
  options: RequestOptions,
  callback: (response: IncomingMessage) => void,
) {
  return url.protocol === 'https:'
    ? httpsRequest(url, options, callback)
    : httpRequest(url, options, callback);
}

function writeProxyResponse(socket: Writable, response: IncomingMessage): void {
  socket.write(
    `HTTP/${response.httpVersion} ${response.statusCode ?? 502} ${response.statusMessage ?? ''}\r\n`,
  );
  for (let index = 0; index < response.rawHeaders.length; index += 2) {
    socket.write(`${response.rawHeaders[index]}: ${response.rawHeaders[index + 1]}\r\n`);
  }
  socket.write('\r\n');
}

if (backendOrigin) {
  app.use('/api', (request, response) => {
    const url = new URL(request.originalUrl, backendOrigin);
    const isMultipart = request.headers['content-type']?.toLowerCase().startsWith('multipart/') ?? false;
    let receivedBytes = 0;
    if (isMultipart) {
      request.on('data', (chunk: Buffer) => {
        receivedBytes += chunk.length;
      });
    }
    let clientDisconnected = false;
    let proxyFailed = false;
    const failProxy = (error: Error) => {
      if (clientDisconnected || proxyFailed) {
        return;
      }
      proxyFailed = true;
      console.error(`Backend API proxy failed for ${request.method} ${request.path}:`, error);
      if (!response.headersSent) {
        response.status(502).send('Backend API unavailable.');
      } else {
        response.destroy();
      }
    };
    const proxy = requestBackend(
      url,
      {
        method: request.method,
        headers: { ...request.headers, host: backendOrigin.host },
      },
      (backendResponse) => {
        backendResponse.on('aborted', () => {
          failProxy(new Error('Backend API response was aborted.'));
        });
        backendResponse.on('close', () => {
          if (!backendResponse.complete) {
            failProxy(new Error('Backend API response closed before completion.'));
          }
        });
        backendResponse.on('error', failProxy);
        response.status(backendResponse.statusCode ?? 502);
        for (const [name, value] of Object.entries(backendResponse.headers)) {
          if (value !== undefined) {
            response.setHeader(name, value);
          }
        }
        backendResponse.pipe(response);
      },
    );
    proxy.setTimeout(30_000, () => proxy.destroy(new Error('Backend API request timed out.')));
    if (isMultipart) {
      response.on('close', () => {
        if (response.statusCode >= 400 || receivedBytes === 0 || !response.writableFinished) {
          const length = request.headers['content-length'];
          console.warn('Multipart proxy diagnostic', {
            method: request.method,
            status: response.writableFinished ? response.statusCode : null,
            contentLength: length && /^\d+$/.test(length) ? length : null,
            transferEncoding: request.headers['transfer-encoding'] === 'chunked' ? 'chunked' : null,
            receivedBytes,
            requestComplete: request.complete,
            upstreamFinished: proxy.writableFinished,
          });
        }
      });
    }
    const abortProxy = () => {
      clientDisconnected = true;
      proxy.destroy();
    };
    request.on('aborted', abortProxy);
    response.on('close', () => {
      if (!response.writableEnded) {
        abortProxy();
      }
    });
    proxy.on('error', (error: Error) => {
      failProxy(error);
    });
    request.pipe(proxy);
  });
}

/**
 * Example Express Rest API endpoints can be defined here.
 * Uncomment and define endpoints as necessary.
 *
 * Example:
 * ```ts
 * app.get('/api/{*splat}', (req, res) => {
 *   // Handle API request
 * });
 * ```
 */

/**
 * Serve static files from /browser
 */
app.use(
  express.static(browserDistFolder, {
    maxAge: '1y',
    index: false,
    redirect: false,
    setHeaders: (response, path) => {
      const filename = basename(path);
      if (
        [
          'index.csr.html',
          'index.html',
          'app-version.json',
          'manifest.webmanifest',
          'ngsw.json',
          'ngsw-worker.js',
          'safety-worker.js',
          'worker-basic.min.js',
        ].includes(filename)
      ) {
        response.setHeader('Cache-Control', 'no-cache, no-store, must-revalidate');
      }
    },
  }),
);

/**
 * Handle all other requests by rendering the Angular application.
 */
app.use((req, res, next) => {
  res.setHeader('Cache-Control', 'no-cache, no-store, must-revalidate');
  angularApp
    .handle(req)
    .then((response) => (response ? writeResponseToNodeResponse(response, res) : next()))
    .catch(next);
});

/**
 * Start the server if this module is the main entry point, or it is ran via PM2.
 * The server listens on the port defined by the `PORT` environment variable, or defaults to 4000.
 */
if (isMainModule(import.meta.url) || process.env['pm_id']) {
  const port = process.env['PORT'] || 4000;
  const server = createServer(app);
  if (backendOrigin) {
    server.on('upgrade', (request, socket, head) => {
      const requestUrl = request.url ?? '/';
      const pathname = new URL(requestUrl, backendOrigin).pathname;
      if (pathname !== '/ws' && !pathname.startsWith('/ws/')) {
        socket.destroy();
        return;
      }

      const proxy = requestBackend(
        new URL(requestUrl, backendOrigin),
        {
          method: request.method ?? 'GET',
          headers: { ...request.headers, host: backendOrigin.host },
        },
        (response) => {
          writeProxyResponse(socket, response);
          response.pipe(socket);
        },
      );
      proxy.on('upgrade', (response, upstream, upstreamHead) => {
        writeProxyResponse(socket, response);
        if (head.length > 0) {
          upstream.write(head);
        }
        if (upstreamHead.length > 0) {
          socket.write(upstreamHead);
        }
        upstream.pipe(socket);
        socket.pipe(upstream);
        upstream.on('error', () => socket.destroy());
        socket.on('error', () => upstream.destroy());
      });
      proxy.on('error', () => socket.destroy());
      proxy.end();
    });
  }
  server.on('error', (error) => {
    throw error;
  });
  server.listen(port, () => {
    console.log(`Node Express server listening on http://localhost:${port}`);
  });
}

/**
 * Request handler used by the Angular CLI (for dev-server and during build) or Firebase Cloud Functions.
 */
export const reqHandler = createNodeRequestHandler(app);
