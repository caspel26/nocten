// voxel path-ish tracer; own procedural textures. usage: vox scene W H spp out.ppm | vox item name out.raw
#include <stdio.h>
#include <stdlib.h>
#include <math.h>
#include <string.h>
#include <stdint.h>
#include <pthread.h>
typedef struct{float x,y,z;}V; static inline V v(float a,float b,float c){V r={a,b,c};return r;}
static inline V add(V a,V b){return v(a.x+b.x,a.y+b.y,a.z+b.z);} static inline V sub(V a,V b){return v(a.x-b.x,a.y-b.y,a.z-b.z);}
static inline V mul(V a,float s){return v(a.x*s,a.y*s,a.z*s);} static inline V had(V a,V b){return v(a.x*b.x,a.y*b.y,a.z*b.z);}
static inline float dot(V a,V b){return a.x*b.x+a.y*b.y+a.z*b.z;} static inline V nrm(V a){return mul(a,1/sqrtf(dot(a,a)));}
static inline V mixv(V a,V b,float t){return add(mul(a,1-t),mul(b,t));}
static inline float cl(float x,float a,float b){return x<a?a:x>b?b:x;}
#define NX 320
#define NY 72
#define NZ 320
enum{AIR,GRASS,DIRT,STONE,SAND,LOG,LEAF,PLANK,ROOF,SNOW,WATER,LAMP,COB,GLASS,TALL,FLOW,FLOW2,PATH,BIRCH,BRICK,MOSS,LANT};
static uint8_t w[NX][NY][NZ];
static inline int G(int x,int y,int z){return (x<0||y<0||z<0||x>=NX||y>=NY||z>=NZ)?AIR:w[x][y][z];}
static void P(int x,int y,int z,int b){if(x>=0&&y>=0&&z>=0&&x<NX&&y<NY&&z<NZ)w[x][y][z]=b;}
static inline uint32_t hs(int a,int b,int c){uint32_t h=a*374761393u+b*668265263u+c*2147483647u*3u+c*1274126177u;h=(h^(h>>13))*1274126177u;return h^(h>>16);}
static inline float hf(int a,int b,int c){return (hs(a,b,c)&0xffffff)/16777216.f;}
static float vn(float x,float y,int s){int i=floorf(x),j=floorf(y);float u=x-i,q=y-j;u=u*u*(3-2*u);q=q*q*(3-2*q);
 return (hf(i,j,s)*(1-u)+hf(i+1,j,s)*u)*(1-q)+(hf(i,j+1,s)*(1-u)+hf(i+1,j+1,s)*u)*q;}
static float fb(float x,float y,int s){return vn(x,y,s)*.55f+vn(x*2.1f,y*2.1f,s+1)*.3f+vn(x*4.3f,y*4.3f,s+2)*.15f;}
static int scene; static V sun,sunc,skyc,cam; static float yaw,pitch; static int WL=22;
typedef struct{V p,c;}LT; static LT lt[64]; static int nl;
typedef struct{V a,b;V c;int m;}BX; static BX bx[40]; static int nb; static V mp; static float myaw; static float mrad=2.4f;
static V hexv(int h){float r=((h>>16)&255)/255.f,g=((h>>8)&255)/255.f,b=(h&255)/255.f;return v(powf(r,2.2f),powf(g,2.2f),powf(b,2.2f));}
static V tex(int b,int f,int tx,int ty,int bx_,int by,int bz,float*a){ // f:0 side 1 top 2 bottom
 *a=1; float n=hf(tx+b*31,ty+f*57,b*7+3), n2=hf(tx/2+b*13,ty/2+f*7,b*5+9); float k=.82f+.36f*(n*.6f+n2*.4f); int wn=scene==1;
 V c;
 switch(b){
 case GRASS: if(f==1){ if(wn){c=hexv(0xeef3fa);k=.94f+.08f*n;} else c=mixv(hexv(0x5b8440),hexv(0x74994c),fb(bx_*.07f,bz*.07f,77)); }
   else if(f==0&&ty<3+(int)(hf(tx,3,1)*2.4f)){ if(wn){c=hexv(0xe9f0f8);k=.95f+.06f*n;} else c=hexv(0x6f9d40);} else c=hexv(0x86603f); break;
 case DIRT: c=hexv(0x86603f); break;
 case PATH: c=hexv(f==1?0xa38a58:0x86603f); if(wn&&f==1){c=hexv(0xd9dfe8);} break;
 case STONE: c=hexv(0x86868a); if(n2>.8f)k*=.86f; break;
 case SAND: c=hexv(0xdccf9f); k=.92f+.14f*n; if(wn&&f==1){c=hexv(0xe7ecf4);} break;
 case LOG: if(f)c=hexv((abs(tx-8)+abs(ty-8))%4<2?0xa98754:0x8b6b3e); else {c=hexv(0x65492c);k*=(hf(tx,ty/5,4)>.6f?.75f:1.05f);} break;
 case BIRCH: c=hexv(0xe3e1da); if(!f&&hf(tx/4,ty,21)>.8f)c=hexv(0x3b3834); break;
 case LEAF: c=wn?hexv(0x3c5e45):mixv(hexv(0x3f7a2c),hexv(0x5b9a38),hf(bx_/3,by/3,bz/3)); k=.6f+.75f*n; if(hf(tx,ty,99)>.80f)*a=0; if(wn&&f==1&&hf(tx,ty,55)>.18f){c=hexv(0xeaf0f7);k=1;*a=1;} break;
 case PLANK: c=hexv(0xa9824f); if(ty%4==3)k*=.62f; else if((tx+(ty/4%2)*8)%16==0)k*=.7f; break;
 case ROOF: c=hexv(0x4d3320); if(ty%4==3)k*=.6f; if(wn&&f==1){c=hexv(0xeef3fa);k=1;} break;
 case SNOW: c=hexv(0xf1f5fb);k=.95f+.06f*n; break;
 case LAMP: c=hexv(0xffd48a);k=.9f+.3f*n2; break;
 case LANT: c=hexv(0xffca78); break;
 case COB: {int e=((tx+(ty/5)*3)%6==0)||ty%5==4; c=hexv(e?0x5b5b60:0x8d8d92);if(wn&&f==1){c=hexv(0xe9eff7);k=1;} break;}
 case MOSS: {int e=((tx+(ty/5)*3)%6==0)||ty%5==4; c=hexv(n2>.55f?0x5f7a45:e?0x505055:0x84848a); break;}
 case BRICK: {int e=(ty%8==7)||((tx+(ty/8)*8)%16==15); c=hexv(e?0x56565c:0x7f7f86); if(ty%8==0&&!e)k*=1.12f; break;}
 case GLASS: c=hexv(0xffcf7a); if(tx==7||tx==8||ty==7||ty==8||tx==0||ty==0||tx==15||ty==15)c=hexv(0x4d3320); break;
 case TALL: {int yy=15-ty; int xx=tx+((yy>6&&hf(tx,4,4)>.5f)?1:0); float hh=4+hf(xx,1,5)*11; *a=(yy<hh&&hf(xx,2,6)>.5f)?1:0; c=hexv(0x5f8f3c);k=.55f+yy*.05f; break;}
 case FLOW: case FLOW2: {int yy=15-ty; *a=0;c=hexv(0x4f8a35); if((tx==7||tx==8)&&yy<8)*a=(tx==7||yy<7);
    int d=abs(tx-7)+abs(yy-9); if(d<4&&d!=3+(tx%2)*0){*a=1;c=d<1?hexv(0xffe27a):b==FLOW?hexv(0xe9e4f7):hexv(0xb78fe8);} break;}
 default:c=v(1,0,1);}
 return mul(c,k);}
typedef struct{float t;V n,c;float em;int b;}HIT;
static int solid(int b){return b!=AIR&&b!=WATER;}
static int boxhit(V o,V d,float tm,HIT*h){ if(!nb)return 0; V oc=sub(o,add(mp,v(0,1.3f,0)));float B=dot(oc,d),C=dot(oc,oc)-mrad*mrad;if(B*B-C<0)return 0;
 float c=cosf(myaw),s=sinf(myaw); V q=sub(o,mp); V O=v(q.x*c-q.z*s,q.y,q.x*s+q.z*c),D=v(d.x*c-d.z*s,d.y,d.x*s+d.z*c); int hit=0;
 for(int i=0;i<nb;i++){float t0=1e-3f,t1=tm;int ax=-1;float o_[3]={O.x,O.y,O.z},d_[3]={D.x,D.y,D.z},a_[3]={bx[i].a.x,bx[i].a.y,bx[i].a.z},b_[3]={bx[i].b.x,bx[i].b.y,bx[i].b.z};int ok=1;
  for(int k=0;k<3;k++){float iv=1/(fabsf(d_[k])<1e-7f?1e-7f:d_[k]);float x=(a_[k]-o_[k])*iv,y=(b_[k]-o_[k])*iv;if(x>y){float z=x;x=y;y=z;}if(x>t0){t0=x;ax=k;}if(y<t1)t1=y;if(t0>t1){ok=0;break;}}
  if(ok&&ax>=0&&t0<tm){tm=t0;hit=1;if(h){V p=add(O,mul(D,t0));V n=v(0,0,0);float sg=d_[ax]>0?-1:1;if(ax==0)n.x=sg;else if(ax==1)n.y=sg;else n.z=sg;
    int X=floorf(p.x*16+.01f),Y=floorf(p.y*16+.01f),Z=floorf(p.z*16+.01f);float k=.75f+.45f*hf(X+i*9,Y,Z);h->c=mul(bx[i].c,bx[i].m?1:k);h->em=bx[i].m?4:0;h->n=v(n.x*c+n.z*s,n.y,-n.x*s+n.z*c);h->t=t0;h->b=200;}}}
 return hit;}
static int trace(V o,V d,float tmax,HIT*h,int water,int shadow){
 HIT mh; int mhit=boxhit(o,d,tmax,shadow?NULL:&mh); if(shadow&&mhit)return 1; if(mhit)tmax=mh.t;
 int x=floorf(o.x),y=floorf(o.y),z=floorf(o.z);int sx=d.x>0?1:-1,sy=d.y>0?1:-1,sz=d.z>0?1:-1;
 float ix=1/(fabsf(d.x)<1e-7f?1e-7f:d.x),iy=1/(fabsf(d.y)<1e-7f?1e-7f:d.y),iz=1/(fabsf(d.z)<1e-7f?1e-7f:d.z);
 float tx=((sx>0?x+1:x)-o.x)*ix,ty=((sy>0?y+1:y)-o.y)*iy,tz=((sz>0?z+1:z)-o.z)*iz;float dx=fabsf(ix),dy=fabsf(iy),dz=fabsf(iz);float t=0;int ax=-1;int prev=AIR;
 for(int i=0;i<700&&t<tmax;i++){
  if(y<0||(y>=NY&&sy>0)||(x<0&&sx<0)||(z<0&&sz<0)||(x>=NX&&sx>0)||(z>=NZ&&sz>0))break;
  int b=G(x,y,z);
  if(b){
   if(b==TALL||b==FLOW||b==FLOW2){ if(!shadow||b!=TALL){ float te=fminf(tx,fminf(ty,tz)); for(int k=0;k<2;k++){ float cx=x+.5f,cz=z+.5f; float nx=.7071f,nz=k?.7071f:-.7071f; float den=d.x*nx+d.z*nz; if(fabsf(den)<1e-5f)continue; float tt=((cx-o.x)*nx+(cz-o.z)*nz)/den; if(tt<t-1e-4f||tt>te+1e-4f||tt<1e-3f||tt>tmax)continue; V p=add(o,mul(d,tt)); float u=(p.x-x),vv=1-(p.y-y); int a_=cl(u*16,0,15),b_=cl(vv*16,0,15);float al; V c=tex(b,0,a_,b_,x,y,z,&al); if(al>0){ if(shadow)return 1; h->t=tt;h->n=v(0,1,0);h->c=c;h->em=0;h->b=b;return 1;} } } }
   else if(b==WATER){ if(water&&prev!=WATER&&ax>=0){ if(!(ax==1&&sy<0)){} else { h->t=t+.12f/fmaxf(.05f,-d.y);h->n=v(0,1,0);h->b=WATER;h->em=0;return 1;} } }
   else if(b==LANT){ // small lantern box
     V a=v(x+.3f,y,z+.3f),bb=v(x+.7f,y+.55f,z+.7f);float t0=t,t1=1e9;float o_[3]={o.x,o.y,o.z},iv[3]={ix,iy,iz},A[3]={a.x,a.y,a.z},B[3]={bb.x,bb.y,bb.z};int ok=1;for(int k=0;k<3;k++){float p=(A[k]-o_[k])*iv[k],q=(B[k]-o_[k])*iv[k];if(p>q){float r=p;p=q;q=r;}if(p>t0)t0=p;if(q<t1)t1=q;if(t0>t1)ok=0;}
     if(ok&&!shadow){V p=add(o,mul(d,t0));int e=(p.y-y>.44f||p.y-y<.06f);h->t=t0;h->n=mul(d,-1);h->c=e?hexv(0x3a3440):hexv(0xffc873);h->em=e?0:5;h->b=b;return 1;}}
   else if(ax>=0){ V p=add(o,mul(d,t)); float u,vv;int f=0; if(ax==0){u=p.z-z;vv=1-(p.y-y);} else if(ax==2){u=p.x-x;vv=1-(p.y-y);} else {u=p.x-x;vv=p.z-z;f=sy<0?1:2;}
     float al;V c=tex(b,f,cl(u*16,0,15),cl(vv*16,0,15),x,y,z,&al);
     if(al>0){ if(shadow)return 1; V n=v(0,0,0); if(ax==0)n.x=-sx;else if(ax==1)n.y=-sy;else n.z=-sz; h->t=t;h->n=n;h->c=c;h->b=b;h->em=b==LAMP?3.2f:(b==GLASS&&scene>=1)?2.2f:(b==GLASS?1.2f:0);return 1;}
   }
  }
  prev=b;
  if(tx<ty&&tx<tz){x+=sx;t=tx;tx+=dx;ax=0;}else if(ty<tz){y+=sy;t=ty;ty+=dy;ax=1;}else{z+=sz;t=tz;tz+=dz;ax=2;}
 }
 if(mhit){*h=mh;return 1;} return 0;}
static V sky(V d,V o){ float y=fmaxf(d.y,0); V c;
 if(scene==0)c=mixv(hexv(0xb9d6f5),hexv(0x5d97e6),powf(y,.55f)); else if(scene==1)c=mixv(hexv(0xdfe6ee),hexv(0xa9b9cc),powf(y,.6f));
 else if(scene==2)c=mul(mixv(hexv(0x223052),hexv(0x0b1026),powf(y,.5f)),1.f); else {float s=powf(fmaxf(0,dot(nrm(v(d.x,0,d.z)),nrm(v(sun.x,0,sun.z)))),2);c=mixv(mixv(hexv(0xc98f86),hexv(0xf6a55c),s),hexv(0x4a4f8c),powf(y,.5f));}
 if(scene==2&&d.y>0){ V a=mul(d,220);int X=floorf(a.x),Y=floorf(a.y),Z=floorf(a.z); if(hs(X,Y,Z)%1500<2)c=add(c,mul(v(.8f,.85f,1),.25f+.6f*hf(X,Y,Z+3))); 
   V m=sun; V r=nrm(v(m.z,0,-m.x)); V u=v(m.y*r.z,m.z*r.x-m.x*r.z,-m.y*r.x); float a1=dot(d,r)/dot(d,m),b1=dot(d,u)/dot(d,m); if(dot(d,m)>0&&fabsf(a1)<.055f&&fabsf(b1)<.055f){int q=(a1+.055f)/.11f*8,s=(b1+.055f)/.11f*8;c=mul(v(.86f,.9f,1),hf(q,s,2)>.7f?.6f:.85f);} }
 if((scene==0||scene==3)){ V m=sun; V r=nrm(v(m.z,0,-m.x)); V u=v(m.y*r.z,m.z*r.x-m.x*r.z,-m.y*r.x); float q=dot(d,m); if(q>0){float a1=fabsf(dot(d,r)/q),b1=fabsf(dot(d,u)/q);float m_=fmaxf(a1,b1); if(m_<.07f)c=v(1.6f,1.45f,1.05f); else c=add(c,mul(sunc,.05f*expf(-(m_-.07f)*7)));} }
 if(d.y>.02f){ float t=(92-o.y)/d.y; float X=(o.x+d.x*t)/11,Z=(o.z+d.z*t)/11; if(t<1500){ float n=fb(floorf(X)*.16f+3,floorf(Z)*.16f+(scene*5),40); if(n>.56f){ float f=.78f*expf(-t/700); V cc=scene==0?v(1,1,1):scene==1?v(.86f,.9f,.96f):scene==2?v(.05f,.06f,.11f):v(.98f,.62f,.5f); c=mixv(c,cc,f);} } }
 return c;}
typedef struct{uint32_t s;}R; static inline float rf(R*r){r->s^=r->s<<13;r->s^=r->s>>17;r->s^=r->s<<5;return (r->s&0xffffff)/16777216.f;}
static V shade(V o,V d,HIT*h,R*r,int depth);
static V radi(V o,V d,R*r,int depth){ HIT h; if(!trace(o,d,420,&h,1,0))return sky(d,o); V c;
 if(h.b==WATER){ V p=add(o,mul(d,h.t)); float s=.035f; float n1=fb(p.x*.9f,p.z*.35f,301)-.5f,n2=fb(p.x*.35f+9,p.z*.9f,302)-.5f; V n=nrm(v(n1*s*2.5f,1,n2*s*2.5f)); float cs=-dot(d,n); float F=.03f+.97f*powf(1-cl(cs,0,1),5); V rd=add(d,mul(n,2*cs)); if(rd.y<.01f)rd.y=.01f; rd=nrm(rd); V refl=depth<1?radi(add(p,v(0,.02f,0)),rd,r,depth+1):sky(rd,p);
   HIT b; V under=v(0,0,0); float dd=30; V rf_=nrm(v(d.x*.75f,d.y,d.z*.75f)); if(trace(add(p,mul(rf_,.01f)),rf_,60,&b,0,0)){under=shade(add(p,mul(rf_,.01f)),rf_,&b,r,2);dd=b.t;}
   V deep=mul(scene==2?hexv(0x0b1530):scene==1?hexv(0x35587c):scene==3?hexv(0x36406b):hexv(0x2560a8),.75f); under=mixv(deep,had(under,v(.45f,.75f,.95f)),expf(-dd*.32f)); c=mixv(under,refl,cl(F+.06f,0,1)); }
 else c=shade(o,d,&h,r,depth);
 float fd=scene==0?.0042f:scene==1?.0105f:scene==2?.007f:.0065f; float f=1-expf(-powf(h.t*fd,1.6f)); V fc=sky(nrm(v(d.x,.02f,d.z)),o); return mixv(c,fc,f);}
static V shade(V o,V d,HIT*h,R*r,int depth){ V p=add(o,mul(d,h->t)); V n=h->n; if(h->em>0)return mul(h->c,h->em>3.9f?1.9f:h->em*.75f); V q=add(p,mul(n,2e-3f));
 float nl_=dot(n,sun); int plant=h->b==TALL||h->b==FLOW||h->b==FLOW2; if(plant)nl_=.8f; V L=v(0,0,0);
 if(nl_>0){ V j=nrm(add(sun,mul(v(rf(r)-.5f,rf(r)-.5f,rf(r)-.5f),.018f))); if(!trace(q,j,160,NULL,0,1))L=mul(sunc,nl_); }
 // sky ambient w/ AO
 int N=depth?1:3; float occ=0; for(int i=0;i<N;i++){ float a=6.2831f*rf(r),z=sqrtf(rf(r)),s=sqrtf(1-z*z); V t=fabsf(n.y)>.5f?v(1,0,0):v(0,1,0); V b=nrm(v(n.y*t.z-n.z*t.y,n.z*t.x-n.x*t.z,n.x*t.y-n.y*t.x)); t=v(b.y*n.z-b.z*n.y,b.z*n.x-b.x*n.z,b.x*n.y-b.y*n.x); V dd=add(add(mul(t,s*cosf(a)),mul(b,s*sinf(a))),mul(n,z)); if(!trace(q,dd,7,NULL,0,1))occ+=1; }
 occ=.28f+.72f*occ/N; float up=.72f+.28f*n.y; if(fabsf(n.x)>.5f)up*=.86f; L=add(L,mul(skyc,occ*up));
 for(int i=0;i<nl;i++){ V l=sub(lt[i].p,q);float d2=dot(l,l); if(d2>220)continue; float dl=sqrtf(d2); V ld=mul(l,1/dl); float c=plant?.7f:dot(ld,n); if(c<=0)continue; if(trace(q,ld,dl-.75f,NULL,0,1))continue; L=add(L,mul(lt[i].c,c/(1+d2*.35f))); }
 return had(h->c,L);}
static int hgt(int x,int z){ float n=fb(x*.018f,z*.018f,5)*26+fb(x*.06f,z*.06f,9)*5; float lx=(x-168)/52.f,lz=(z-190)/40.f; float lake=expf(-(lx*lx+lz*lz)*1.1f); float h=14+n-lake*24; float far=cl((z-215)/70.f,0,1);h+=far*far*17; return cl((int)h,8,60);}
static int gy(int x,int z){for(int y=NY-1;y>0;y--){int b=G(x,y,z);if(solid(b)&&b!=LEAF&&b!=TALL&&b!=FLOW&&b!=FLOW2)return y;}return 0;}
static void tree(int x,int z,int s){int g=gy(x,z);if(G(x,g,z)!=GRASS)return;int H=4+hs(x,z,3)%3+s;int bk=hs(x,z,8)%3==0?BIRCH:LOG;for(int i=1;i<=H;i++)P(x,g+i,z,bk);for(int dy=-2;dy<=1+(s>1);dy++){int rr=dy<0?2+(s>1):1+(s>1&&dy<1);for(int a=-rr;a<=rr;a++)for(int b=-rr;b<=rr;b++){if(abs(a)==rr&&abs(b)==rr&&(dy>=0||hf(x+a,g+dy,z+b)>.5f))continue;if(G(x+a,g+H+dy,z+b)==AIR)P(x+a,g+H+dy,z+b,LEAF);}}}
static void light(int x,int y,int z,int c,float s){lt[nl].p=v(x+.5f,y+.4f,z+.5f);lt[nl++].c=mul(hexv(c),s);}
static void flat(int x0,int z0,int x1,int z1,int y,int top){for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++){for(int k=y+1;k<NY;k++)P(x,k,z,AIR);for(int k=y-6;k<y;k++)if(G(x,k,z)==AIR||G(x,k,z)==WATER)P(x,k,z,DIRT);P(x,y,z,top);}}
static void house(int x,int y,int z,int wx,int wz){ flat(x-1,z-1,x+wx,z+wz,y,COB); for(int h=1;h<=4;h++)for(int a=0;a<wx;a++)for(int b=0;b<wz;b++){int e=a==0||b==0||a==wx-1||b==wz-1;int c=(a==0||a==wx-1)&&(b==0||b==wz-1);if(!e)continue;P(x+a,y+h,z+b,c?LOG:h==1?COB:PLANK);if(!c&&(h==2||h==3)&&((a%3==2&&(b==0||b==wz-1))||(b%3==2&&(a==0||a==wx-1))))P(x+a,y+h,z+b,GLASS);}
 for(int k=0;k<=wx/2+1;k++)for(int b=-1;b<=wz;b++){P(x-1+k,y+4+k,z+b,ROOF);P(x+wx-k,y+4+k,z+b,ROOF);if(b==0||b==wz-1)for(int a=x+k;a<x+wx-k;a++)P(a,y+4+k,z+b,PLANK);}}
static void build(){
 for(int x=0;x<NX;x++)for(int z=0;z<NZ;z++){int h=hgt(x,z);for(int y=0;y<=h;y++)P(x,y,z,y<h-3?STONE:y<h?DIRT:h<=WL+1?SAND:GRASS);for(int y=h+1;y<=WL;y++)P(x,y,z,WATER);}
}
static void deco(int x0,int z0,float td){for(int x=2;x<NX-2;x++)for(int z=2;z<NZ-2;z++){ if(z>x0*0+z0&&hf(x,z,70)<td*(.3f+1.6f*fb(x*.04f,z*.04f,88)))tree(x,z,hs(x,z,2)%3); }
 for(int x=2;x<NX-2;x++)for(int z=2;z<NZ-2;z++){int g=gy(x,z);if(G(x,g,z)==GRASS&&G(x,g+1,z)==AIR&&scene!=1){float r=hf(x,z,71);if(r<.16f)P(x,g+1,z,TALL);else if(r<.185f)P(x,g+1,z,FLOW);else if(r<.2f)P(x,g+1,z,FLOW2);}}}
static void mob(V p,float yw){mp=p;myaw=yw;
#define B(x0,y0,z0,x1,y1,z1,c,m) bx[nb++]=(BX){v(x0,y0,z0),v(x1,y1,z1),hexv(c),m}
 int st=0x6e6a78,mo=0x55604a,pl=0xc79bff;
 B(-.62f,1.0f,-.32f,.62f,1.95f,.32f,st,0);B(-.42f,.72f,-.24f,.42f,1.02f,.24f,mo,0);B(-.36f,1.98f,-.34f,.36f,2.6f,.32f,st,0);B(-.4f,2.42f,-.38f,.4f,2.66f,.36f,mo,0);
 B(-.98f,.55f,-.2f,-.64f,1.85f,.2f,st,0);B(.64f,1.35f,-1.0f,.98f,1.72f,.2f,st,0);B(-1.02f,1.55f,-.25f,-.6f,1.99f,.25f,mo,0);B(.6f,1.5f,-.25f,1.02f,1.99f,.25f,mo,0);B(-.4f,0,-.2f,-.06f,.74f,.2f,st,0);B(.06f,0,-.2f,.4f,.74f,.2f,st,0);
 B(-.24f,2.2f,-.36f,-.08f,2.32f,-.33f,pl,1);B(.08f,2.2f,-.36f,.24f,2.32f,-.33f,pl,1);B(-.1f,1.45f,-.34f,.1f,1.65f,-.31f,pl,1);}
static void setup(){ sun=nrm(v(-.55f,.62f,-.42f));sunc=v(1.25f,1.12f,.88f);skyc=v(.34f,.42f,.56f);
 build();
 if(scene<=1){ // lakeside
  cam=v(168.5f,0,139.5f); int g=30; flat(150,120,184,141,g,GRASS); flat(163,142,182,143,g,GRASS); flat(166,144,186,146,g-1,GRASS); flat(156,142,162,144,g-1,GRASS); flat(158,145,165,148,g-2,GRASS); flat(166,147,176,150,g-3,GRASS); flat(158,149,165,154,g-5,SAND); flat(166,151,178,155,g-6,SAND); cam.y=g+1+1.62f; yaw=.10f;pitch=-.15f;
  house(139,26,160,9,8); for(int x=138;x<156;x++)for(int z=166;z<172;z++)if(G(x,27,z)==WATER)P(x,27,z,WATER);
  deco(0,150,.016f); tree(190,147,2);tree(194,152,2);tree(188,157,1);tree(150,146,2);tree(143,149,2);
  for(int x=163;x<174;x++)for(int z=138;z<143;z++)if(G(x,g+1,z)>=TALL)P(x,g+1,z,AIR);
  if(scene==1){sun=nrm(v(-.45f,.7f,-.5f));sunc=v(.40f,.40f,.42f);skyc=v(.52f,.57f,.66f);}
  if(scene==0)light(149,30,165,0xffc070,0);nl=0;
 } else if(scene==2){ int g=30;cam=v(168.5f,g+2.62f,139.5f);sun=nrm(v(.34f,.42f,.84f));sunc=v(.16f,.2f,.34f);skyc=v(.055f,.075f,.15f);
  flat(140,130,200,176,g,GRASS);for(int z=132;z<176;z++){int c=168+(int)(3*sinf(z*.13f));for(int x=c-2;x<=c+2;x++)P(x,g,z,PATH);}
  house(150,g,150,9,9);house(178,g,156,10,8);house(153,g,166,9,8);deco(0,150,.014f);
  int L[][2]={{163,146},{173,153},{162,160},{173,167},{158,148},{180,151}};for(int i=0;i<6;i++){int x=L[i][0],z=L[i][1];for(int k=1;k<3;k++)P(x,g+k,z,LOG);P(x,g+3,z,LANT);light(x,g+3,z,0xffb45a,i<4?5.5f:3.5f);}
  yaw=0;pitch=-.09f;
 } else { int g=30;cam=v(168.5f,g+2.62f,139.5f);sun=nrm(v(-.62f,.26f,.74f));sunc=v(2.0f,1.1f,.55f);skyc=v(.27f,.26f,.38f);
  flat(136,128,204,186,g,GRASS);for(int x=136;x<204;x++)for(int z=130;z<186;z++){float n=fb(x*.12f,z*.12f,60);if(n>.52f)P(x,g,z,n>.6f?COB:MOSS);}
  for(int i=0;i<9;i++){int a=i%2?1:-1;int z=148+i/2*7;int x=168+a*(8+(i%3));int H=3+hs(i,3,4)%6;for(int k=1;k<=H;k++)for(int q=0;q<2;q++)for(int s=0;s<2;s++)P(x+q,g+k,z+s,hf(k,i,q)>.6f?MOSS:BRICK);for(int q=-1;q<3;q++)for(int s=-1;s<3;s++)if(hf(q,s,i)>.35f)P(x+q,g+1,z+s,BRICK);}
  for(int x=152;x<186;x++)for(int k=1;k<9-abs(x-169)/6+(int)(hs(x/3,1,2)%4);k++)if(!(abs(x-169)<4&&k<7))for(int s=0;s<2;s++)P(x,g+k,183+s,hf(x,k,2)>.65f?MOSS:BRICK);
  deco(0,176,.012f);for(int x=160;x<178;x++)for(int z=138;z<152;z++)if(G(x,g+1,z)!=AIR&&hf(x,z,1)>.3f&&G(x,g+1,z)>=TALL)P(x,g+1,z,AIR);
  mob(v(170.1f,g+1,145.8f),.2f);yaw=.02f;pitch=-.1f; }
}
static int W_,H_,SP;static float*img;static int next;static pthread_mutex_t mx=PTHREAD_MUTEX_INITIALIZER;
static void*work(void*a){R r={12345u+(uint32_t)(size_t)a*7919};float f=tanf(70*.5f*M_PI/180);float cy=cosf(yaw),sy=sinf(yaw),cp=cosf(pitch),sp=sinf(pitch);V F=v(sy*cp,sp,cy*cp),Rr=v(-cy,0,sy);V U=v(F.y*0-0,0,0);U=v(Rr.y*F.z-Rr.z*F.y,Rr.z*F.x-Rr.x*F.z,Rr.x*F.y-Rr.y*F.x);
 for(;;){pthread_mutex_lock(&mx);int y=next++;pthread_mutex_unlock(&mx);if(y>=H_)return 0;for(int x=0;x<W_;x++){V c=v(0,0,0);r.s=hs(x,y,7)|1;for(int s=0;s<SP;s++){int q=SP>=4?2:1;float jx=(s%q+rf(&r))/q,jy=(s/q%q+rf(&r))/q;float u=((x+jx)/W_*2-1)*f*W_/H_,vv=(1-(y+jy)/H_*2)*f;V d=nrm(add(F,add(mul(Rr,u),mul(U,vv))));V k=radi(cam,d,&r,0);k.x=fminf(k.x,3);k.y=fminf(k.y,3);k.z=fminf(k.z,3);c=add(c,k);}float*p=img+3*(y*W_+x);p[0]=c.x/SP;p[1]=c.y/SP;p[2]=c.z/SP;}}}
static uint8_t tm_(float x){x=x*(1+x*.12f)/(1+x*.38f)*1.12f;return cl(powf(cl(x,0,1),1/2.2f)*255+.5f,0,255);}
int main(int c,char**a){scene=atoi(a[1]);W_=atoi(a[2]);H_=atoi(a[3]);SP=atoi(a[4]);setup();img=malloc(12l*W_*H_);pthread_t t[2];for(long i=0;i<2;i++)pthread_create(t+i,0,work,(void*)i);for(int i=0;i<2;i++)pthread_join(t[i],0);
 FILE*f=fopen(a[5],"wb");fprintf(f,"P6\n%d %d\n255\n",W_,H_);uint8_t*b=malloc(3l*W_*H_);for(long i=0;i<3l*W_*H_;i++)b[i]=tm_(img[i]);fwrite(b,1,3l*W_*H_,f);fclose(f);}
