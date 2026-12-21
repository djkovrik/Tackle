"""Exercise the loopback handler with synthetic data. No proxy or external service."""
import http.client
import threading
import unittest

import server


class ProbeHttpTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        server.sources = server.fixtures()
        cls.http = server.ThreadingHTTPServer(("127.0.0.1", 0), server.Handler)
        cls.thread = threading.Thread(target=cls.http.serve_forever)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls):
        cls.http.shutdown()
        cls.thread.join()
        cls.http.server_close()

    def request(self, path, status, byte_range=None, method="GET"):
        connection = http.client.HTTPConnection(*self.http.server_address, timeout=5)
        self.addCleanup(connection.close)
        headers = {} if byte_range is None else {"Range": byte_range}
        connection.request(method, path, headers=headers)
        response = connection.getresponse()
        self.assertEqual(status, response.status)
        return response.headers, response.read()

    def test_paths(self):
        mp3 = server.sources["/tone.mp3"][1]
        for path in ("/tone.mp3", "/tone", "/tone.mp3?v=1&case=q", "/tone.mp3?hint=audio"):
            headers, data = self.request(path, 200)
            self.assertEqual("audio/mpeg", headers["Content-Type"])
            self.assertEqual(mp3, data)
        for path in ("/clip.mp4", "/silent.mp4"):
            headers, data = self.request(path, 200)
            self.assertEqual("video/mp4", headers["Content-Type"])
            self.assertEqual(server.sources[path][1], data)
        for path in ("/", "/../server.py", "/tone?x=1", "http://invalid.example/tone"):
            self.request(path, 404)

    def test_ranges(self):
        mp3 = server.sources["/tone"][1]
        headers, data = self.request("/tone", 200, "bytes=0-1", "HEAD")
        self.assertEqual(str(len(mp3)), headers["Content-Length"])
        self.assertNotIn("Content-Range", headers)
        self.assertFalse(data)
        for value in ("other=0-1", "bytes=0-1,4-5"):
            self.assertEqual(mp3, self.request("/tone", 200, value)[1])
        for value, expected in (("ByTeS=0-1", mp3[:2]), ("bytes=-3", mp3[-3:]), ("bytes=3-", mp3[3:])):
            self.assertEqual(expected, self.request("/tone", 206, value)[1])
        headers, data = self.request("/tone", 416, f"bytes={len(mp3)}-")
        self.assertEqual(f"bytes */{len(mp3)}", headers["Content-Range"])
        self.assertEqual("0", headers["Content-Length"])
        self.assertFalse(data)


if __name__ == "__main__":
    unittest.main()
