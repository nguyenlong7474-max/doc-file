const out = document.getElementById('out');
const type = new URLSearchParams(location.search).get('t');
async function main() {
  if (['jpg','jpeg','png','gif','webp','bmp'].includes(type)) {
    const img = new Image(); img.src = 'file'; out.replaceChildren(img); return;
  }
  const data = await (await fetch('file')).arrayBuffer();
  out.textContent = '';
  if (type === 'pdf') return showPdf(data);
  if (type === 'docx') {
    await docx.renderAsync(data, out);
    // Thu trang Word vừa bằng chiều ngang màn hình
    const widths = [...out.querySelectorAll('section.docx')].map(s => s.offsetWidth);
    if (widths.length) document.querySelector('meta[name=viewport]').content = 'width=' + (Math.max(...widths) + 16);
    return;
  }
  if (type === 'txt') {
    const pre = document.createElement('pre');
    pre.textContent = new TextDecoder().decode(data); out.append(pre); return;
  }
  const wb = type === 'csv'
    ? XLSX.read(new TextDecoder().decode(data), {type:'string', raw:true})
    : XLSX.read(data, {type:'array'});
  const show = n => out.innerHTML = XLSX.utils.sheet_to_html(wb.Sheets[n]);
  for (const n of wb.SheetNames) {
    const b = document.createElement('button');
    b.textContent = n; b.onclick = () => show(n);
    document.getElementById('tabs').append(b);
  }
  show(wb.SheetNames[0]);
}
main().catch(() => out.textContent = 'Không đọc được file này.');

const loadScript = src => new Promise((ok, no) => {
  const s = document.createElement('script'); s.src = src; s.onload = ok; s.onerror = no; document.head.append(s);
});

// PDF.js: vẽ cả con dấu, chữ ký và ô biểu mẫu; chỉ vẽ trang đang xem để đỡ tốn bộ nhớ
async function showPdf(data) {
  await loadScript('pdf.min.js');
  await loadScript('pdf.worker.min.js'); // nạp sẵn để chạy không cần worker riêng
  pdfjsLib.GlobalWorkerOptions.workerSrc = 'pdf.worker.min.js';
  const doc = await pdfjsLib.getDocument({data: new Uint8Array(data), isEvalSupported: false}).promise;
  const w = document.documentElement.clientWidth - 16;
  const first = (await doc.getPage(1)).getViewport({scale: 1});
  const ratio = first.height / first.width;
  const io = new IntersectionObserver(es => es.forEach(e => e.isIntersecting ? draw(e.target) : free(e.target)),
                                      {rootMargin: '600px'});
  async function draw(box) {
    if (box._on) return;
    box._on = true;
    const page = await doc.getPage(+box.dataset.n);
    const k = w / page.getViewport({scale: 1}).width;
    const vp = page.getViewport({scale: k * 2});
    const c = document.createElement('canvas');
    c.width = vp.width; c.height = vp.height; c.style.width = '100%';
    await page.render({canvasContext: c.getContext('2d'), viewport: vp,
                       annotationMode: pdfjsLib.AnnotationMode.ENABLE}).promise;
    if (!box._on) { c.width = 0; return; }
    box.style.height = (vp.height / 2) + 'px';
    box.replaceChildren(c); box._c = c;
  }
  function free(box) {
    box._on = false;
    if (box._c) { box._c.width = 0; box._c = null; box.replaceChildren(); }
  }
  out.textContent = '';
  for (let n = 1; n <= doc.numPages; n++) {
    const box = document.createElement('div');
    box.dataset.n = n;
    box.style.cssText = 'width:' + w + 'px;height:' + (w * ratio) + 'px;margin:0 0 8px;background:#fff;box-shadow:0 0 3px #888';
    out.append(box); io.observe(box);
  }
}
