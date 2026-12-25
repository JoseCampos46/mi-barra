/* Lee un DWG y escribe su DXF, sin internet. Usa LibreDWG (GPL v3 o posterior): https://www.gnu.org/software/libredwg/ */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "config.h"
#include "dwg.h"
#include "bits.h"
#include "out_dxf.h"

int main(int n, char **v) {
  static Dwg_Data d; Bit_Chain o; int e;
  if (n < 3) return 2;
  memset(&d, 0, sizeof d);
  e = dwg_read_file(v[1], &d);
  if (e >= DWG_ERR_CRITICAL) { printf("ERROR %d\n", e); return 1; }
  memset(&o, 0, sizeof o);
  o.version = o.from_version = d.header.version;
  o.codepage = d.header.codepage;
  o.fh = fopen(v[2], "wb");
  if (!o.fh) return 3;
  e = dwg_write_dxf(&o, &d);
  if (fclose(o.fh)) return 3;
  printf("OK %d\n", e);
  _Exit(e >= DWG_ERR_CRITICAL ? 4 : 0);
}
