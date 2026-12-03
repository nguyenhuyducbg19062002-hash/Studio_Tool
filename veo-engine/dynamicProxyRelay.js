// dynamicProxyRelay.js - Trạm chuyển tiếp Proxy cục bộ cho từng Chrome worker
// Giúp thay đổi Proxy tức thì trong thời gian thực mà KHÔNG CẦN khởi động lại Chrome

const http = require('http');
const net = require('net');

class DynamicProxyRelay {
    constructor(options = {}) {
        this.workerIndex = options.workerIndex || 0;
        this.currentProxy = options.proxy || null;
        this.server = null;
        this.localPort = 0;
        this.activeSockets = new Set();
        this.log = options.log || ((msg) => console.log(`[Relay #${this.workerIndex + 1}] ${msg}`));
    }

    setProxy(proxyInfo) {
        this.currentProxy = proxyInfo;
        const targetStr = proxyInfo ? proxyInfo.chromeFlag : 'Trực tiếp (Không Proxy)';
        this.log(`🔄 Upstream proxy chuyển sang: ${targetStr} [Áp dụng tức thì cho Chrome]`);

        // Đóng các kết nối keep-alive cũ để Chrome mở ngay kết nối qua proxy mới
        for (const s of this.activeSockets) {
            try { s.destroy(); } catch (_) {}
        }
        this.activeSockets.clear();
    }

    async start() {
        return new Promise((resolve, reject) => {
            this.server = http.createServer((req, res) => {
                this.handleHttpRequest(req, res);
            });

            this.server.on('connect', (req, clientSocket, head) => {
                this.handleConnect(req, clientSocket, head);
            });

            // Lắng nghe trên cổng ngẫu nhiên khả dụng của 127.0.0.1
            this.server.listen(0, '127.0.0.1', () => {
                this.localPort = this.server.address().port;
                this.log(`Sẵn sàng chuyển tiếp tại 127.0.0.1:${this.localPort}`);
                resolve(this.localPort);
            });

            this.server.on('error', reject);
        });
    }

    // Xử lý HTTP GET/POST thông thường
    handleHttpRequest(req, res) {
        try {
            const u = new URL(req.url, 'http://' + (req.headers.host || 'localhost'));
            const headers = { ...req.headers };
            delete headers['proxy-connection'];

            if (!this.currentProxy) {
                // Kết nối trực tiếp
                const outReq = http.request({
                    host: u.hostname,
                    port: u.port || 80,
                    method: req.method,
                    path: u.pathname + u.search,
                    headers
                }, (outRes) => {
                    res.writeHead(outRes.statusCode, outRes.headers);
                    outRes.pipe(res);
                });
                outReq.on('error', (e) => {
                    if (!res.headersSent) res.writeHead(502);
                    res.end('Bad Gateway: ' + e.message);
                });
                req.pipe(outReq);
            } else if (this.currentProxy.protocol === 'socks5' || this.currentProxy.protocol === 'socks4') {
                // SOCKS proxy cho plain HTTP
                this.handleSocksHttpRequest(req, res, u);
            } else {
                // HTTP/HTTPS proxy
                const proxyHeaders = { ...headers };
                if (this.currentProxy.hasAuth) {
                    const cred = Buffer.from(this.currentProxy.username + ':' + this.currentProxy.password).toString('base64');
                    proxyHeaders['Proxy-Authorization'] = 'Basic ' + cred;
                }
                const outReq = http.request({
                    host: this.currentProxy.host,
                    port: this.currentProxy.port,
                    method: req.method,
                    path: req.url,
                    headers: proxyHeaders
                }, (outRes) => {
                    res.writeHead(outRes.statusCode, outRes.headers);
                    outRes.pipe(res);
                });
                outReq.on('error', (e) => {
                    if (!res.headersSent) res.writeHead(502);
                    res.end('Bad Gateway Proxy: ' + e.message);
                });
                req.pipe(outReq);
            }
        } catch (err) {
            if (!res.headersSent) res.writeHead(500);
            res.end('Proxy Relay Error: ' + err.message);
        }
    }

    // Xử lý HTTPS CONNECT Tunneling (99% lưu lượng web hiện nay)
    handleConnect(req, clientSocket, head) {
        this.activeSockets.add(clientSocket);
        clientSocket.on('close', () => this.activeSockets.delete(clientSocket));
        clientSocket.on('error', () => {
            this.activeSockets.delete(clientSocket);
            clientSocket.destroy();
        });

        const [destHost, destPortStr] = req.url.split(':');
        const destPort = parseInt(destPortStr, 10) || 443;

        if (!this.currentProxy) {
            // Trực tiếp (Direct)
            const upstream = net.connect(destPort, destHost, () => {
                clientSocket.write('HTTP/1.1 200 Connection Established\r\n\r\n');
                if (head && head.length) upstream.write(head);
                upstream.pipe(clientSocket);
                clientSocket.pipe(upstream);
            });
            upstream.on('error', () => clientSocket.destroy());
            clientSocket.on('error', () => upstream.destroy());
            this.activeSockets.add(upstream);
            upstream.on('close', () => this.activeSockets.delete(upstream));
            return;
        }

        if (this.currentProxy.protocol === 'socks5') {
            this.connectViaSocks5(destHost, destPort, clientSocket, head);
            return;
        }

        // Chuyển tiếp qua HTTP Proxy
        const upstream = net.connect(this.currentProxy.port, this.currentProxy.host, () => {
            let connectReq = `CONNECT ${destHost}:${destPort} HTTP/1.1\r\nHost: ${destHost}:${destPort}\r\n`;
            if (this.currentProxy.hasAuth) {
                const cred = Buffer.from(this.currentProxy.username + ':' + this.currentProxy.password).toString('base64');
                connectReq += `Proxy-Authorization: Basic ${cred}\r\n`;
            }
            connectReq += '\r\n';
            upstream.write(connectReq);

            let buffer = '';
            const onData = (chunk) => {
                buffer += chunk.toString('latin1');
                const headerEnd = buffer.indexOf('\r\n\r\n');
                if (headerEnd !== -1) {
                    upstream.off('data', onData);
                    const statusLine = buffer.split('\r\n')[0] || '';
                    if (statusLine.includes('200')) {
                        clientSocket.write('HTTP/1.1 200 Connection Established\r\n\r\n');
                        const remainder = Buffer.from(buffer.substring(headerEnd + 4), 'latin1');
                        if (remainder.length) clientSocket.write(remainder);
                        if (head && head.length) upstream.write(head);
                        upstream.pipe(clientSocket);
                        clientSocket.pipe(upstream);
                    } else {
                        try { clientSocket.write('HTTP/1.1 502 Bad Gateway\r\n\r\n'); } catch (_) {}
                        clientSocket.destroy();
                        upstream.destroy();
                    }
                }
            };
            upstream.on('data', onData);
        });

        upstream.on('error', () => {
            try { clientSocket.write('HTTP/1.1 502 Bad Gateway\r\n\r\n'); } catch (_) {}
            clientSocket.destroy();
        });
        this.activeSockets.add(upstream);
        upstream.on('close', () => this.activeSockets.delete(upstream));
    }

    // Kết nối SOCKS5 thuần theo chuẩn RFC 1928 & RFC 1929
    connectViaSocks5(destHost, destPort, clientSocket, head) {
        const upstream = net.connect(this.currentProxy.port, this.currentProxy.host, () => {
            const hasAuth = this.currentProxy.hasAuth;
            // 1. Gửi gói tin Negotiation
            if (hasAuth) {
                upstream.write(Buffer.from([0x05, 0x02, 0x00, 0x02])); // SOCKS5, 2 methods: NO_AUTH, USER_PASS
            } else {
                upstream.write(Buffer.from([0x05, 0x01, 0x00])); // SOCKS5, NO_AUTH
            }

            let state = 'AUTH_METHOD';

            const onSocksData = (chunk) => {
                if (state === 'AUTH_METHOD') {
                    if (chunk.length < 2 || chunk[0] !== 0x05) {
                        clientSocket.destroy();
                        upstream.destroy();
                        return;
                    }
                    const method = chunk[1];
                    if (method === 0x02 && hasAuth) {
                        // Xác thực Username/Password (RFC 1929)
                        state = 'AUTH_SUBMIT';
                        const uBuf = Buffer.from(this.currentProxy.username, 'utf8');
                        const pBuf = Buffer.from(this.currentProxy.password, 'utf8');
                        const authPacket = Buffer.concat([
                            Buffer.from([0x01, uBuf.length]),
                            uBuf,
                            Buffer.from([pBuf.length]),
                            pBuf
                        ]);
                        upstream.write(authPacket);
                    } else if (method === 0x00) {
                        // Không cần auth -> gửi Connect request
                        this.sendSocks5Connect(upstream, destHost, destPort);
                        state = 'CONNECT_REPLY';
                    } else {
                        clientSocket.destroy();
                        upstream.destroy();
                    }
                } else if (state === 'AUTH_SUBMIT') {
                    if (chunk[1] === 0x00) {
                        // Auth thành công
                        this.sendSocks5Connect(upstream, destHost, destPort);
                        state = 'CONNECT_REPLY';
                    } else {
                        clientSocket.destroy();
                        upstream.destroy();
                    }
                } else if (state === 'CONNECT_REPLY') {
                    upstream.off('data', onSocksData);
                    if (chunk[1] === 0x00) {
                        // Kết nối SOCKS5 thành công!
                        clientSocket.write('HTTP/1.1 200 Connection Established\r\n\r\n');
                        if (head && head.length) upstream.write(head);
                        upstream.pipe(clientSocket);
                        clientSocket.pipe(upstream);
                    } else {
                        try { clientSocket.write('HTTP/1.1 502 Bad Gateway\r\n\r\n'); } catch (_) {}
                        clientSocket.destroy();
                        upstream.destroy();
                    }
                }
            };
            upstream.on('data', onSocksData);
        });

        upstream.on('error', () => {
            try { clientSocket.write('HTTP/1.1 502 Bad Gateway\r\n\r\n'); } catch (_) {}
            clientSocket.destroy();
        });
        this.activeSockets.add(upstream);
        upstream.on('close', () => this.activeSockets.delete(upstream));
    }

    sendSocks5Connect(socket, host, port) {
        const hostBuf = Buffer.from(host, 'utf8');
        const portBuf = Buffer.alloc(2);
        portBuf.writeUInt16BE(port, 0);
        const req = Buffer.concat([
            Buffer.from([0x05, 0x01, 0x00, 0x03, hostBuf.length]),
            hostBuf,
            portBuf
        ]);
        socket.write(req);
    }

    handleSocksHttpRequest(req, res, u) {
        // Tạo tunnel qua SOCKS cho plain HTTP
        const fakeClient = new (require('stream').PassThrough)();
        this.connectViaSocks5(u.hostname, parseInt(u.port, 10) || 80, fakeClient, Buffer.alloc(0));
    }

    async close() {
        for (const s of this.activeSockets) {
            try { s.destroy(); } catch (_) {}
        }
        this.activeSockets.clear();
        if (this.server) {
            return new Promise((resolve) => {
                this.server.close(() => resolve(true));
            });
        }
    }
}

module.exports = DynamicProxyRelay;
