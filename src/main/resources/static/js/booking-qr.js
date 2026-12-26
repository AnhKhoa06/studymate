(function () {
  "use strict";

  // Bo ma QR Version 1..5 muc sua loi L (1 khoi Reed-Solomon duy nhat, toi da 106 byte)
  var VERSIONS = [
    { v: 1, size: 21, data: 19, ecc: 7, align: [] },
    { v: 2, size: 25, data: 34, ecc: 10, align: [18] },
    { v: 3, size: 29, data: 55, ecc: 15, align: [22] },
    { v: 4, size: 33, data: 80, ecc: 20, align: [26] },
    { v: 5, size: 37, data: 108, ecc: 26, align: [30] }
  ];

  // Format bits cho EC-L (01) + mask 0..7 (da XOR voi 101010000010010)
  var FORMAT_BITS = [
    0x77c4, 0x72f3, 0x7daa, 0x789d, 0x662f, 0x6318, 0x6c41, 0x6976
  ];

  var GF_EXP = new Array(512);
  var GF_LOG = new Array(256);
  (function initGf() {
    var x = 1;
    for (var i = 0; i < 255; i++) {
      GF_EXP[i] = x;
      GF_LOG[x] = i;
      x <<= 1;
      if (x & 0x100) x ^= 0x11d;
    }
    for (var j = 255; j < 512; j++) {
      GF_EXP[j] = GF_EXP[j - 255];
    }
  })();

  function gfMul(a, b) {
    if (a === 0 || b === 0) return 0;
    return GF_EXP[GF_LOG[a] + GF_LOG[b]];
  }

  function rsGenerator(degree) {
    var poly = [1];
    for (var i = 0; i < degree; i++) {
      var next = new Array(poly.length + 1).fill(0);
      var root = GF_EXP[i];
      for (var j = 0; j < poly.length; j++) {
        next[j] ^= poly[j];
        next[j + 1] ^= gfMul(poly[j], root);
      }
      poly = next;
    }
    return poly;
  }

  function rsCompute(data, eccCount) {
    var gen = rsGenerator(eccCount);
    var res = new Array(eccCount).fill(0);
    for (var i = 0; i < data.length; i++) {
      var factor = data[i] ^ res.shift();
      res.push(0);
      if (factor !== 0) {
        for (var j = 0; j < eccCount; j++) {
          res[j] ^= gfMul(gen[j + 1], factor);
        }
      }
    }
    return res;
  }

  function toUtf8Bytes(str) {
    var encoded = unescape(encodeURIComponent(str));
    var bytes = [];
    for (var i = 0; i < encoded.length; i++) {
      bytes.push(encoded.charCodeAt(i));
    }
    return bytes;
  }

  function encodeData(bytes, dataCap) {
    var bits = [];
    function pushBits(val, len) {
      for (var i = len - 1; i >= 0; i--) {
        bits.push((val >> i) & 1);
      }
    }
    pushBits(4, 4); // Byte mode
    pushBits(bytes.length, 8);
    for (var i = 0; i < bytes.length; i++) {
      pushBits(bytes[i], 8);
    }
    var maxBits = dataCap * 8;
    for (var t = 0; t < 4 && bits.length < maxBits; t++) {
      bits.push(0);
    }
    while (bits.length % 8 !== 0) {
      bits.push(0);
    }
    var padBytes = [0xec, 0x11];
    var p = 0;
    while (bits.length < maxBits) {
      pushBits(padBytes[p % 2], 8);
      p++;
    }
    var out = [];
    for (var b = 0; b < bits.length; b += 8) {
      var val = 0;
      for (var k = 0; k < 8; k++) {
        val = (val << 1) | bits[b + k];
      }
      out.push(val);
    }
    return out;
  }

  function buildQrMatrix(text) {
    var bytes = toUtf8Bytes(text);
    var spec = null;
    for (var i = 0; i < VERSIONS.length; i++) {
      if (bytes.length + 2 <= VERSIONS[i].data) {
        spec = VERSIONS[i];
        break;
      }
    }
    if (!spec) return null;

    var data = encodeData(bytes, spec.data);
    var ecc = rsCompute(data, spec.ecc);
    var codewords = data.concat(ecc);

    var n = spec.size;
    var grid = [];
    var isFunc = [];
    for (var r = 0; r < n; r++) {
      grid.push(new Array(n).fill(0));
      isFunc.push(new Array(n).fill(false));
    }

    function setFunc(r, c, dark) {
      grid[r][c] = dark ? 1 : 0;
      isFunc[r][c] = true;
    }

    function drawFinder(row, col) {
      for (var dr = -1; dr <= 7; dr++) {
        for (var dc = -1; dc <= 7; dc++) {
          var rr = row + dr;
          var cc = col + dc;
          if (rr < 0 || rr >= n || cc < 0 || cc >= n) continue;
          var inBorder = dr === 0 || dr === 6 || dc === 0 || dc === 6;
          var inCenter = dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4;
          var isSep = dr === -1 || dr === 7 || dc === -1 || dc === 7;
          setFunc(rr, cc, !isSep && (inBorder || inCenter));
        }
      }
    }

    drawFinder(0, 0);
    drawFinder(0, n - 7);
    drawFinder(n - 7, 0);

    for (var a = 0; a < spec.align.length; a++) {
      var center = spec.align[a];
      for (var dr = -2; dr <= 2; dr++) {
        for (var dc = -2; dc <= 2; dc++) {
          var dark = Math.max(Math.abs(dr), Math.abs(dc)) !== 1;
          setFunc(center + dr, center + dc, dark);
        }
      }
    }

    for (var t = 8; t < n - 8; t++) {
      setFunc(6, t, t % 2 === 0);
      setFunc(t, 6, t % 2 === 0);
    }
    setFunc(n - 8, 8, true);

    // Giu cho vung format info
    for (var f = 0; f < 9; f++) {
      if (f !== 6) {
        isFunc[8][f] = true;
        isFunc[f][8] = true;
      }
    }
    for (var f2 = 0; f2 < 8; f2++) {
      isFunc[8][n - 1 - f2] = true;
      isFunc[n - 1 - f2][8] = true;
    }

    // Dien bit du lieu theo zigzag
    var bitIdx = 0;
    var totalBits = codewords.length * 8;
    var up = true;
    for (var right = n - 1; right >= 1; right -= 2) {
      if (right === 6) right = 5;
      for (var step = 0; step < n; step++) {
        var row = up ? n - 1 - step : step;
        for (var dx = 0; dx < 2; dx++) {
          var col = right - dx;
          if (!isFunc[row][col] && bitIdx < totalBits) {
            var byteVal = codewords[bitIdx >> 3];
            var bit = (byteVal >> (7 - (bitIdx & 7))) & 1;
            // Dung mask 0: (row + col) % 2 === 0
            grid[row][col] = bit ^ ((row + col) % 2 === 0 ? 1 : 0);
            bitIdx++;
          }
        }
      }
      up = !up;
    }

    // Ghi format info cho mask 0 (EC-L)
    var fmt = FORMAT_BITS[0];
    for (var i1 = 0; i1 < 6; i1++) grid[8][i1] = (fmt >> (14 - i1)) & 1;
    grid[8][7] = (fmt >> 8) & 1;
    grid[8][8] = (fmt >> 7) & 1;
    grid[7][8] = (fmt >> 6) & 1;
    for (var i2 = 0; i2 < 6; i2++) grid[5 - i2][8] = (fmt >> (5 - i2)) & 1;

    for (var j1 = 0; j1 < 7; j1++) grid[n - 1 - j1][8] = (fmt >> (14 - j1)) & 1;
    for (var j2 = 0; j2 < 8; j2++) grid[8][n - 8 + j2] = (fmt >> (7 - j2)) & 1;

    return grid;
  }

  function renderSvg(matrix, sizePx) {
    var n = matrix.length;
    var quiet = 2;
    var total = n + quiet * 2;
    var paths = [];
    for (var r = 0; r < n; r++) {
      for (var c = 0; c < n; c++) {
        if (matrix[r][c] === 1) {
          paths.push("M" + (c + quiet) + "," + (r + quiet) + "h1v1h-1z");
        }
      }
    }
    var svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    svg.setAttribute("viewBox", "0 0 " + total + " " + total);
    svg.setAttribute("width", String(sizePx));
    svg.setAttribute("height", String(sizePx));
    svg.setAttribute("role", "img");
    svg.setAttribute("aria-label", "Mã QR check-in phòng học");
    svg.style.background = "#ffffff";
    svg.style.borderRadius = "4px";

    var path = document.createElementNS("http://www.w3.org/2000/svg", "path");
    path.setAttribute("d", paths.join(""));
    path.setAttribute("fill", "#0f172a");
    svg.appendChild(path);
    return svg;
  }

  document.addEventListener("DOMContentLoaded", function () {
    var holders = document.querySelectorAll("[data-qr-path]");
    Array.prototype.forEach.call(holders, function (el) {
      var rel = el.getAttribute("data-qr-path");
      if (!rel) return;
      var payload = window.location.origin + rel;
      var matrix = buildQrMatrix(payload);
      if (!matrix) {
        matrix = buildQrMatrix(rel);
      }
      if (matrix) {
        el.innerHTML = "";
        el.appendChild(renderSvg(matrix, 88));
      }
    });
  });
})();
