const out = document.getElementById('out');
const type = new URLSearchParams(location.search).get('t');
async function main() {
  if (['jpg','jpeg','png','gif','webp','bmp'].includes(type)) {
    const img = new Image(); img.src = 'file'; out.replaceChildren(img); return;
  }
  const data = await (await fetch('file')).arrayBuffer();
  out.textContent = '';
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
