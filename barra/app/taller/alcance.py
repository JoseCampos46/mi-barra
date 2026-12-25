import re,os,glob,sys
SRC=os.path.join(os.path.dirname(os.path.abspath(__file__)),"..","src","main","java","co","jose","mibarra")
DUENOS={
 'calcu':['CalculadoraActivity','TablaActivity','MedidasActivity'],
 'nivel':['NivelActivity'],
 'radio':['RadioRelojActivity','RelojActivity','RadioActivity','ReproductorActivity','TvActivity','RelojService','NocheActivity'],
 'grabar':['GrabadoraActivity'],
 'escan':['EscanerActivity','CodigoActivity','LimpioActivity'],
 'gps':['GpsActivity','ParadasActivity','LugaresActivity','AquiEstoyActivity','ChequeoActivity','TransporteActivity','RecorridoActivity','RecorridoService','MisLugaresActivity','PuntoActivity','CompartirActivity','NavegarActivity'],
 'telefono':['tel.AccionReceiver','tel.GrabandoService','tel.LlamadaActivity','tel.MarcadorActivity','tel.AccesoTel','tel.LlamadaService','BloqueosActivity','BloqueoVpn'],
 'correo':['CorreosActivity'],
 'cobro':['CobroActivity','CuentaActivity','ProveedoresActivity','AbonosActivity'],
 'notas':['NotasActivity','ComprasActivity','EscribirActivity','HojaActivity'],
 'medir':['MedirActivity'],
 'camara':['CamaraActivity','MiniCamaraActivity','MiniCamaraService'],
 'red':['WifiActivity','SenalActivity','BluetoothActivity'],
 'enciclo':['EnciclopediaActivity'],
 'boton':['BarraService','FrenoActivity','MainActivity','PantallazoActivity','GrabarActivity','GrabarService','OrganizarActivity','Teselas$Pantallazo','Teselas$Word','Teselas$Grabar','Teselas$Luz','Teselas$Menu'],
 'teclado':['TecladoMiBarra','TecladoAjustesActivity'],
 'externo':['InicioActivity','PuertaActivity','DatosProvider','AppsActivity','RecordatoriosActivity','Recordatorios$Alarma','AvisoCitas','SaludosActivity','ControlTvActivity','PreciosActivity','GastosActivity'],
}
DUENO={c:g for g,cs in DUENOS.items() for c in cs}
def archivos():
    d={}
    for p in glob.glob(SRC+'/**/*.java',recursive=True):
        rel=os.path.relpath(p,SRC)[:-5].replace('/','.')
        s=open(p).read()
        s=re.sub(r'/\*.*?\*/','',s,flags=re.S); s=re.sub(r'//[^\n]*','',s); s=re.sub(r'"(?:\\.|[^"\\])*"','""',s)
        d[rel]=s
    return d
F=archivos()
SIMPLE={k.split('.')[-1]:k for k in F}
def refs(k):
    toks=set(re.findall(r'\b[A-Z][A-Za-z0-9_]*\b',F[k]))
    return {SIMPLE[t] for t in toks if t in SIMPLE and SIMPLE[t]!=k}
def archivo_de(comp): return comp.split('$')[0]
def alcance(grupo, inicio, componentes):
    """componentes: lista de nombres (sin punto) declarables. Devuelve set de componentes a declarar."""
    vis=set(); pila=list(inicio)
    while pila:
        k=pila.pop()
        if k in vis or k not in F: continue
        # ¿es un componente de otro dueño? (archivo que es en sí un componente)
        d=DUENO.get(k)
        if d is not None and d!=grupo and k not in inicio: continue
        vis.add(k); pila.extend(refs(k))
    out=set()
    for c in componentes:
        d=DUENO.get(c)
        if d is not None and d!=grupo: continue
        if archivo_de(c) in vis or d==grupo: out.add(c)
    return out
