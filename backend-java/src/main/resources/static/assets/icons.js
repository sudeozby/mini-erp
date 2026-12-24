const paths={
 grid:["M3 3h7v7H3z","M14 3h7v7h-7z","M3 14h7v7H3z","M14 14h7v7h-7z"],
 folder:["M3 7V5a1 1 0 0 1 1-1h5l2 3h9a1 1 0 0 1 1 1v11a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V7Z"],
 box:["m12 3 9 5-9 5-9-5 9-5Z","M3 8v9l9 5 9-5V8","M12 13v9","m7.5 5.5 9 5"],
 users:["M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2","M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8Z","M22 21v-2a4 4 0 0 0-3-3.87","M16 3.13a4 4 0 0 1 0 7.75"],
 stock:["M3 21h18","M6 17v-4","M12 17V7","M18 17V3"],
 cart:["M3 3h2l3 12h11l3-8H6","M9 20h.01","M18 20h.01"],
 file:["M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8Z","M14 2v6h6","M8 13h8","M8 17h5"],
 settings:["M4 7h16","M4 17h16","M8 4v6","M16 14v6"],
 shield:["M12 3 3 7v5c0 5 9 9 9 9s9-4 9-9V7l-9-4Z","m8 12 3 3 5-6"],
 arrow:["M5 12h14","m14 7 5 5-5 5"],menu:["M4 6h16","M4 12h16","M4 18h16"],logout:["M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4","M9 12h12","m16 7 5 5-5 5"]};
export function icon(name){const ns="http://www.w3.org/2000/svg",svg=document.createElementNS(ns,"svg");for(const [k,v]of Object.entries({viewBox:"0 0 24 24",fill:"none",stroke:"currentColor","stroke-width":"1.6","stroke-linecap":"round","stroke-linejoin":"round","aria-hidden":"true"}))svg.setAttribute(k,v);for(const d of paths[name]||paths.grid){const p=document.createElementNS(ns,"path");p.setAttribute("d",d);svg.append(p);}return svg;}
